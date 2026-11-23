package fr.appelsimule.llm

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.errors.OverloadedException
import com.anthropic.errors.RateLimitException
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import java.time.Duration

/** Un tour de conversation : ce que l'enfant a dit (user) ou ce que le personnage a répondu (assistant). */
data class Turn(val fromCharacter: Boolean, val text: String)

sealed class ClaudeResult {
    data class Reply(val text: String, val hangUp: Boolean) : ClaudeResult()
    data class Failure(val userMessage: String, val cause: Throwable? = null) : ClaudeResult()
}

/**
 * Appelle Claude via le SDK officiel Anthropic pour Java/Kotlin.
 * Appels bloquants : à lancer sur Dispatchers.IO.
 */
class ClaudeClient(
    apiKey: String,
    private val model: String,
    private val language: CallLanguage = CallLanguage.FR,
) : AutoCloseable {

    private val client: AnthropicClient = AnthropicOkHttpClient.builder()
        .apiKey(apiKey)
        .timeout(Duration.ofSeconds(40))
        .maxRetries(2)
        .build()

    fun reply(system: String, history: List<Turn>): ClaudeResult {
        val builder = MessageCreateParams.builder()
            .model(model)
            .maxTokens(2000L)
            .system(system)
            // Effort bas : réponses rapides, c'est une conversation au téléphone.
            .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.LOW).build())

        // Bascule automatique vers un autre modèle si le modèle principal refuse la demande.
        if (model.startsWith("claude-opus") || model.startsWith("claude-sonnet")) {
            builder.putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
            builder.putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
        }

        history.forEach { t ->
            if (t.fromCharacter) builder.addAssistantMessage(t.text) else builder.addUserMessage(t.text)
        }

        return try {
            val response = client.messages().create(builder.build())
            val refused = response.stopReason().map { it == StopReason.REFUSAL }.orElse(false)
            val raw = response.content()
                .mapNotNull { block -> block.text().orElse(null)?.text() }
                .joinToString(" ")
            if (refused || raw.isBlank()) {
                ClaudeResult.Reply(PromptBuilder.crackle(language), hangUp = false)
            } else {
                val (text, hangUp) = PromptBuilder.splitHangUp(raw)
                ClaudeResult.Reply(text, hangUp)
            }
        } catch (e: UnauthorizedException) {
            ClaudeResult.Failure("Clé API refusée. Vérifie-la dans les réglages.", e)
        } catch (e: OverloadedException) {
            ClaudeResult.Failure("Claude est surchargé, réessaie dans un instant.", e)
        } catch (e: RateLimitException) {
            ClaudeResult.Failure("Trop de demandes à Claude pour le moment.", e)
        } catch (e: AnthropicServiceException) {
            ClaudeResult.Failure("Erreur de Claude (code ${e.statusCode()}).", e)
        } catch (e: AnthropicIoException) {
            ClaudeResult.Failure("Pas de connexion Internet.", e)
        }
    }

    override fun close() = client.close()
}
