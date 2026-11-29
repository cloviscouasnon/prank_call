package fr.appelsimule.call

import android.content.Context
import fr.appelsimule.data.CallPlan
import fr.appelsimule.data.Character
import fr.appelsimule.data.Storage
import fr.appelsimule.llm.ClaudeClient
import fr.appelsimule.llm.ClaudeResult
import fr.appelsimule.llm.PromptBuilder
import fr.appelsimule.llm.Turn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Phase { RINGING, TALKING, ENDED }
enum class Doing { IDLE, LISTENING, THINKING, SPEAKING }

data class CallUiState(
    val phase: Phase = Phase.RINGING,
    val seconds: Int = 0,
    val muted: Boolean = false,
    val speaker: Boolean = false,
    val doing: Doing = Doing.IDLE,
    val transcript: List<Turn> = emptyList(),
    val error: String? = null,
)

/**
 * Déroulé d'un appel : sonnerie, décroché, puis boucle
 * écouter l'enfant -> demander à Claude -> faire parler le personnage.
 */
class CallSession(
    context: Context,
    private val scope: CoroutineScope,
    val character: Character,
    plan: CallPlan,
    storage: Storage,
) {
    private val _state = MutableStateFlow(CallUiState(speaker = storage.speakerByDefault))
    val state: StateFlow<CallUiState> = _state

    private val language = plan.language
    private val speaker = Speaker(context)
    private val listener = Listener(context, language)
    private val audio = CallAudio(context)
    private val claude: ClaudeClient? =
        storage.apiKey.takeIf { it.isNotBlank() }?.let { ClaudeClient(it, storage.model, language) }

    private val system = PromptBuilder.systemPrompt(
        language, character.nameFor(language), character.personality, plan.plan, plan.kids,
    )
    private val history = mutableListOf<Turn>()
    private var opener: Deferred<ClaudeResult>? = null
    private var conversation: Job? = null
    private var timer: Job? = null
    private var startedAt = 0L

    /** Pendant que ça sonne, on prépare déjà la première phrase pour qu'elle arrive sans attendre. */
    fun prefetchOpener() {
        if (opener != null) return
        opener = scope.async(Dispatchers.IO) { ask(listOf(Turn(false, PromptBuilder.pickedUp(language)))) }
        scope.launch { speaker.configure(character, language, forCall = true) }
    }

    fun answer() {
        if (_state.value.phase != Phase.RINGING) return
        prefetchOpener()
        _state.update { it.copy(phase = Phase.TALKING) }
        audio.start(_state.value.speaker)
        startedAt = System.currentTimeMillis()
        timer = scope.launch {
            while (isActive) {
                delay(1000)
                _state.update { it.copy(seconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()) }
            }
        }
        conversation = scope.launch { runConversation() }
    }

    private suspend fun runConversation() {
        history += Turn(false, PromptBuilder.pickedUp(language))
        delay(800) // le temps de porter le téléphone à l'oreille
        var result = opener!!.await()
        var turns = 0
        var silences = 0

        while (true) {
            when (val r = result) {
                is ClaudeResult.Failure -> {
                    _state.update { it.copy(error = r.userMessage) }
                    say(PromptBuilder.badLine(language))
                    hangUp()
                    return
                }
                is ClaudeResult.Reply -> {
                    history += Turn(true, r.text)
                    publishTranscript()
                    say(r.text)
                    if (r.hangUp) { delay(600); hangUp(); return }
                }
            }

            // Au tour de l'enfant.
            val heard = if (_state.value.muted) { delay(4000); Hearing.Silence } else {
                _state.update { it.copy(doing = Doing.LISTENING) }
                listener.listenOnce()
            }
            val text = when (heard) {
                is Hearing.Heard -> { silences = 0; PromptBuilder.formatHeard(heard.alternatives, language) }
                is Hearing.Silence -> { silences++; PromptBuilder.SILENCE }
                is Hearing.Error -> {
                    silences++
                    if (heard.code == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
                        _state.update { it.copy(error = "Autorise le micro dans les réglages de l'appli.") }
                    PromptBuilder.SILENCE
                }
            }
            turns++
            val minutes = (System.currentTimeMillis() - startedAt) / 60_000.0
            if (turns >= 20 || silences >= 5) { say(PromptBuilder.mustGo(language)); hangUp(); return }
            val wrapUp = turns >= 12 || minutes >= 4.0 || silences >= 3
            history += Turn(false, if (wrapUp) text + "\n" + PromptBuilder.wrapUpNote(language) else text)
            publishTranscript()

            _state.update { it.copy(doing = Doing.THINKING) }
            result = ask(history.toList())
        }
    }

    private suspend fun ask(turns: List<Turn>): ClaudeResult {
        val c = claude ?: return ClaudeResult.Failure("Aucune clé API : ajoute-la dans les réglages.")
        return withContext(Dispatchers.IO) {
            runCatching { c.reply(system, turns) }
                .getOrElse { ClaudeResult.Failure("Erreur inattendue : ${it.message}", it) }
        }
    }

    private suspend fun say(text: String) {
        _state.update { it.copy(doing = Doing.SPEAKING) }
        audio.reapply() // la reconnaissance vocale a pu changer la sortie (haut-parleur/écouteur)
        speaker.speak(text)
        _state.update { it.copy(doing = Doing.IDLE) }
    }

    private fun publishTranscript() = _state.update { it.copy(transcript = history.toList()) }

    fun toggleMute() = _state.update { it.copy(muted = !it.muted) }

    fun toggleSpeaker() {
        val on = !_state.value.speaker
        _state.update { it.copy(speaker = on) }
        if (_state.value.phase == Phase.TALKING) audio.setSpeaker(on)
    }

    /** Fin d'appel (raccroché par l'enfant, par le personnage, refusé ou sans réponse). */
    fun hangUp() {
        if (_state.value.phase == Phase.ENDED) return
        val wasTalking = _state.value.phase == Phase.TALKING
        _state.update { it.copy(phase = Phase.ENDED, doing = Doing.IDLE) }
        timer?.cancel()
        conversation?.cancel() // sans effet gênant si on est appelé depuis la conversation elle-même
        listener.stop()
        speaker.stop()
        if (wasTalking) audio.stop()
    }

    fun release() {
        hangUp()
        opener?.cancel()
        listener.destroy()
        speaker.shutdown()
        runCatching { claude?.close() }
    }
}
