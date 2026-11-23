package fr.appelsimule.llm

import java.util.Locale

/** Langue d'un appel : reconnaissance vocale, réponses de Claude et voix suivent ce choix. */
enum class CallLanguage(val code: String, val speechTag: String, val label: String) {
    FR("fr", "fr-FR", "Français"),
    EN("en", "en-US", "English");

    val locale: Locale get() = Locale.forLanguageTag(speechTag)

    companion object {
        fun fromCode(code: String?): CallLanguage = entries.firstOrNull { it.code == code } ?: FR
    }
}
