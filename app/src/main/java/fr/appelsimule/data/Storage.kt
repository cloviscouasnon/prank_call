package fr.appelsimule.data

import android.content.Context
import org.json.JSONArray
import fr.appelsimule.llm.CallLanguage
import org.json.JSONObject

/** Stockage simple dans des SharedPreferences privées à l'appli. */
class Storage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("appel_magique", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString(KEY_API, "") ?: ""
        set(v) = prefs.edit().putString(KEY_API, v.trim()).apply()

    var model: String
        get() = prefs.getString(KEY_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(v) = prefs.edit().putString(KEY_MODEL, v).apply()

    /** Haut-parleur activé dès le décroché (pratique si l'enfant ne colle pas le téléphone à l'oreille). */
    var speakerByDefault: Boolean
        get() = prefs.getBoolean(KEY_SPEAKER, false)
        set(v) = prefs.edit().putBoolean(KEY_SPEAKER, v).apply()

    /** Dernière description des enfants saisie (préremplie au prochain appel). */
    var lastKids: String
        get() = prefs.getString(KEY_KIDS, DEFAULT_KIDS) ?: DEFAULT_KIDS
        set(v) = prefs.edit().putString(KEY_KIDS, v).apply()

    /** Dernière langue choisie pour un appel. */
    var lastLanguage: CallLanguage
        get() = CallLanguage.fromCode(prefs.getString(KEY_LANG, null))
        set(v) = prefs.edit().putString(KEY_LANG, v.code).apply()

    fun characters(): List<Character> {
        val raw = prefs.getString(KEY_CHARS, null) ?: return DefaultCharacters.all.also { saveCharacters(it) }
        return runCatching { JSONArray(raw).toCharacters() }.getOrDefault(DefaultCharacters.all)
    }

    fun saveCharacters(list: List<Character>) {
        prefs.edit().putString(KEY_CHARS, list.toJsonArray().toString()).apply()
    }

    fun upsertCharacter(c: Character) {
        val list = characters().toMutableList()
        val i = list.indexOfFirst { it.id == c.id }
        if (i >= 0) list[i] = c else list.add(c)
        saveCharacters(list)
    }

    fun deleteCharacter(id: String) = saveCharacters(characters().filterNot { it.id == id })

    fun character(id: String): Character? = characters().firstOrNull { it.id == id }

    var pendingCall: CallPlan?
        get() = prefs.getString(KEY_CALL, null)?.let { runCatching { CallPlan.fromJson(JSONObject(it)) }.getOrNull() }
        set(v) {
            if (v == null) prefs.edit().remove(KEY_CALL).apply()
            else prefs.edit().putString(KEY_CALL, v.toJson().toString()).apply()
        }

    companion object {
        const val DEFAULT_MODEL = "claude-opus-5-5"
        val MODELS = listOf(
            "claude-opus-5-5" to "Claude Opus 5.5 (le plus naturel)",
            "claude-sonnet-5-5" to "Claude Sonnet 5.5 (plus rapide)",
            "claude-haiku-5-5" to "Claude Haiku 5.5 (le plus rapide, le moins cher)",
        )
        const val DEFAULT_KIDS = "Trois enfants : un de 4 ans, un de 2 ans et demi et un bébé de 6 mois."
        private const val KEY_API = "api_key"
        private const val KEY_MODEL = "model"
        private const val KEY_SPEAKER = "speaker"
        private const val KEY_KIDS = "kids"
        private const val KEY_CHARS = "characters"
        private const val KEY_CALL = "pending_call"
        private const val KEY_LANG = "language"
    }
}
