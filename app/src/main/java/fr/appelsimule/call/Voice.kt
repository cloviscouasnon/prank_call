package fr.appelsimule.call

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import fr.appelsimule.data.Character
import fr.appelsimule.llm.CallLanguage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

private const val TAG = "AppelMagique"

/** Synthèse vocale (français ou anglais), réglée selon le personnage. */
class Speaker(context: Context) {
    private val ready = CompletableDeferred<Boolean>()
    private val pending = ConcurrentHashMap<String, (Unit) -> Unit>()

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready.complete(status == TextToSpeech.SUCCESS)
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String) {}
            override fun onDone(utteranceId: String) { pending.remove(utteranceId)?.invoke(Unit) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String) { pending.remove(utteranceId)?.invoke(Unit) }
            override fun onError(utteranceId: String, errorCode: Int) { pending.remove(utteranceId)?.invoke(Unit) }
            override fun onStop(utteranceId: String, interrupted: Boolean) { pending.remove(utteranceId)?.invoke(Unit) }
        })
    }

    suspend fun awaitReady(): Boolean = ready.await()

    /** Voix installées sur le téléphone pour une langue (français ou anglais). */
    suspend fun voicesFor(language: CallLanguage): List<Voice> {
        if (!awaitReady()) return emptyList()
        val preferredCountry = language.locale.country
        return runCatching {
            tts.voices.orEmpty()
                .filter { it.locale.language == language.code && it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true }
                // Meilleure qualité d'abord (les voix basse qualité sonnent métalliques).
                .sortedWith(compareBy({ it.locale.country != preferredCountry }, { -it.quality }, { it.isNetworkConnectionRequired }, { it.name }))
        }.getOrDefault(emptyList())
    }

    suspend fun configure(character: Character, language: CallLanguage, forCall: Boolean) {
        if (!awaitReady()) return
        tts.language = language.locale
        val chosen = character.voiceFor(language)
            ?.let { name -> runCatching { tts.voices?.firstOrNull { it.name == name } }.getOrNull() }
            ?: if (character.preferMaleVoice) voicesFor(language).firstOrNull { isLikelyMaleVoice(it) } else null
        chosen?.let { tts.voice = it }
        tts.setPitch(character.pitch)
        tts.setSpeechRate(character.speechRate)
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(if (forCall) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
    }

    /** Dit le texte et rend la main quand c'est fini. */
    suspend fun speak(text: String) {
        if (text.isBlank() || !awaitReady()) return
        val id = UUID.randomUUID().toString()
        suspendCancellableCoroutine { cont ->
            pending[id] = { if (cont.isActive) cont.resume(Unit) }
            cont.invokeOnCancellation { pending.remove(id); tts.stop() }
            val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id)
            if (result != TextToSpeech.SUCCESS) pending.remove(id)?.invoke(Unit)
        }
    }

    fun stop() = tts.stop()
    fun shutdown() = tts.shutdown()
}

/** Identifiants de voix masculines du moteur Google (ex : « fr-fr-x-frd-local »). */
private val GOOGLE_MALE_VOICE_IDS = setOf(
    "frb", "frd", "vlf", // français (France)
    "cab", "cad",        // français (Canada)
    "iol", "iom", "tpd", // anglais (US)
    "gbb", "gbd", "rjs", // anglais (GB)
    "aub", "aud",        // anglais (Australie)
)

/**
 * Android ne donne pas le genre d'une voix : on le devine d'après son nom ou les
 * « features » exposées par les moteurs courants (Google, Samsung…).
 */
fun isLikelyMaleVoice(voice: Voice): Boolean {
    val name = voice.name.lowercase()
    val features = voice.features.orEmpty().map { it.lowercase() }
    if ("female" in name || features.any { "female" in it }) return false
    if ("male" in name || features.any { it == "male" || it.endsWith("gender=male") }) return true
    // Samsung : « fr-FR-SMTm00 » (m = homme, f = femme).
    if (Regex("smtm\\d").containsMatchIn(name)) return true
    // Google : « <langue>-x-<id>-local » ou « -network ».
    val googleId = Regex("-x-([a-z]{3})").find(name)?.groupValues?.get(1)
    return googleId != null && googleId in GOOGLE_MALE_VOICE_IDS
}

sealed class Hearing {
    data class Heard(val alternatives: List<String>) : Hearing()
    data object Silence : Hearing()
    data class Error(val code: Int) : Hearing()
}

/**
 * Reconnaissance vocale Android (français ou anglais). Réglée pour laisser du temps
 * aux petits (pauses longues, résultats partiels gardés si la fin est ratée).
 * Doit être utilisée depuis le thread principal.
 */
class Listener(private val context: Context, private val language: CallLanguage) {
    private val recognizer: SpeechRecognizer? =
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null

    val available get() = recognizer != null

    suspend fun listenOnce(): Hearing {
        val rec = recognizer ?: return Hearing.Error(-1)
        return suspendCancellableCoroutine { cont ->
            var lastPartial: List<String> = emptyList()
            fun finish(h: Hearing) { if (cont.isActive) cont.resume(h) }

            rec.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { lastPartial = it }
                }
                override fun onResults(results: Bundle?) {
                    val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.filter { it.isNotBlank() }.orEmpty().ifEmpty { lastPartial }
                    finish(if (list.isEmpty()) Hearing.Silence else Hearing.Heard(list))
                }
                override fun onError(error: Int) {
                    Log.d(TAG, "SpeechRecognizer error $error")
                    when {
                        lastPartial.isNotEmpty() -> finish(Hearing.Heard(lastPartial))
                        error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> finish(Hearing.Silence)
                        else -> finish(Hearing.Error(error))
                    }
                }
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.speechTag)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                // Les petits font des pauses : on attend un peu plus avant de couper.
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
            }
            cont.invokeOnCancellation { runCatching { rec.cancel() } }
            rec.startListening(intent)
        }
    }

    fun stop() = runCatching { recognizer?.cancel() }
    fun destroy() = runCatching { recognizer?.destroy() }
}

/**
 * Son « téléphone » : écouteur par défaut, haut-parleur à la demande.
 * La reconnaissance vocale (qui tourne dans l'appli Google) peut changer la sortie
 * en cours d'appel : on réimpose la sortie voulue dès qu'elle change.
 */
class CallAudio(context: Context) {
    private val am = context.getSystemService(AudioManager::class.java)
    private val executor = context.mainExecutor
    private var previousMode = AudioManager.MODE_NORMAL
    private var wantSpeaker = false
    private var active = false

    private val deviceListener: Any? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            AudioManager.OnCommunicationDeviceChangedListener { device ->
                if (active && device?.type != wantedType()) {
                    Log.d(TAG, "Sortie audio changée (${device?.type}), on remet ${wantedType()}")
                    reapply()
                }
            }
        else null

    fun start(speaker: Boolean) {
        previousMode = am.mode
        active = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.addOnCommunicationDeviceChangedListener(executor, deviceListener as AudioManager.OnCommunicationDeviceChangedListener)
        }
        setSpeaker(speaker)
    }

    fun setSpeaker(on: Boolean) {
        wantSpeaker = on
        reapply()
    }

    /** Remet le mode appel et la sortie voulue (à appeler aussi avant chaque réplique). */
    fun reapply() {
        if (!active) return
        if (am.mode != AudioManager.MODE_IN_COMMUNICATION) am.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val wanted = wantedType()
            if (am.communicationDevice?.type != wanted) {
                am.availableCommunicationDevices.firstOrNull { it.type == wanted }?.let { am.setCommunicationDevice(it) }
            }
        } else {
            @Suppress("DEPRECATION")
            if (am.isSpeakerphoneOn != wantSpeaker) am.isSpeakerphoneOn = wantSpeaker
        }
    }

    private fun wantedType() =
        if (wantSpeaker) AudioDeviceInfo.TYPE_BUILTIN_SPEAKER else AudioDeviceInfo.TYPE_BUILTIN_EARPIECE

    @Suppress("DEPRECATION")
    fun stop() {
        if (!active) return
        active = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.removeOnCommunicationDeviceChangedListener(deviceListener as AudioManager.OnCommunicationDeviceChangedListener)
            am.clearCommunicationDevice()
        } else {
            am.isSpeakerphoneOn = false
        }
        am.mode = previousMode
    }
}
