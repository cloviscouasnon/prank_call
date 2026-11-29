package fr.appelsimule.data

import org.json.JSONArray
import org.json.JSONObject
import fr.appelsimule.llm.CallLanguage
import java.util.UUID

/** Un personnage qui peut « appeler » (Père Noël, lutin…). */
data class Character(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    /** Nom utilisé par le personnage dans les appels en anglais (ex : Santa Claus). Vide = même nom. */
    val englishName: String = "",
    /** Ligne affichée sous le nom, comme sur un vrai appel (« Mobile », « Pôle Nord »…). */
    val subtitle: String = "Mobile",
    /** Personnalité, façon de parler, détails de son univers. */
    val personality: String,
    /** Chemin d'une photo copiée dans le stockage de l'appli, ou null. */
    val photoPath: String? = null,
    /** Nom d'une voix TextToSpeech française précise (null = voix française par défaut). */
    val voiceName: String? = null,
    /** Nom d'une voix TextToSpeech anglaise précise (null = voix anglaise par défaut). */
    val voiceNameEn: String? = null,
    /** 1.0 = normal ; < 1 plus grave. */
    val pitch: Float = 1.0f,
    /** 1.0 = normal ; < 1 plus lent. */
    val speechRate: Float = 1.0f,
    /** Si aucune voix précise n'est choisie, prendre automatiquement une voix d'homme. */
    val preferMaleVoice: Boolean = false,
) {
    fun nameFor(language: CallLanguage) =
        if (language == CallLanguage.EN && englishName.isNotBlank()) englishName else name

    fun voiceFor(language: CallLanguage) = if (language == CallLanguage.EN) voiceNameEn else voiceName

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("subtitle", subtitle)
        .put("personality", personality).put("photoPath", photoPath ?: JSONObject.NULL)
        .put("voiceName", voiceName ?: JSONObject.NULL)
        .put("englishName", englishName)
        .put("voiceNameEn", voiceNameEn ?: JSONObject.NULL)
        .put("pitch", pitch.toDouble()).put("speechRate", speechRate.toDouble())
        .put("preferMaleVoice", preferMaleVoice)

    companion object {
        fun fromJson(o: JSONObject): Character {
            val c = parse(o)
            // Installations existantes : le Père Noël enregistré avant la voix grave passe
            // en voix d'homme ; s'il a encore ses réglages d'origine (0.75 / 0.9), on les baisse aussi.
            if (c.id == SANTA_ID && !o.has("preferMaleVoice")) {
                val untouched = c.pitch == 0.75f && c.speechRate == 0.9f
                return c.copy(
                    preferMaleVoice = true,
                    pitch = if (untouched) SANTA_PITCH else c.pitch,
                    speechRate = if (untouched) SANTA_RATE else c.speechRate,
                )
            }
            // Anciens réglages par défaut trop extrêmes (voix métallique) : on les adoucit
            // seulement si l'utilisateur ne les a pas modifiés.
            OLD_DEFAULTS[c.id]?.let { (oldPitch, oldRate, newPitch) ->
                if (c.pitch == oldPitch && c.speechRate == oldRate) return c.copy(pitch = newPitch)
            }
            return c
        }

        /** id -> (ancienne hauteur, vitesse, nouvelle hauteur). */
        private val OLD_DEFAULTS = mapOf(
            SANTA_ID to Triple(0.6f, SANTA_RATE, SANTA_PITCH),
            "lutin" to Triple(1.3f, 1.05f, 1.15f),
            "petite-souris" to Triple(1.2f, 1.0f, 1.1f),
        )

        private fun parse(o: JSONObject) = Character(
            id = o.getString("id"),
            name = o.getString("name"),
            subtitle = o.optString("subtitle", "Mobile"),
            personality = o.optString("personality", ""),
            photoPath = o.optStringOrNull("photoPath"),
            voiceName = o.optStringOrNull("voiceName"),
            englishName = o.optString("englishName", ""),
            voiceNameEn = o.optStringOrNull("voiceNameEn"),
            pitch = o.optDouble("pitch", 1.0).toFloat(),
            speechRate = o.optDouble("speechRate", 1.0).toFloat(),
            preferMaleVoice = o.optBoolean("preferMaleVoice", false),
        )
    }
}

internal const val SANTA_ID = "pere-noel"
/**
 * Voix grave du Père Noël. La voix d'homme est déjà grave : en dessous d'environ 0.85,
 * la synthèse devient métallique.
 */
internal const val SANTA_PITCH = 0.85f
internal const val SANTA_RATE = 0.85f

/** Un appel programmé (un seul à la fois dans cette version). */
data class CallPlan(
    val characterId: String,
    /** Le « plan » de l'appel écrit par le parent. */
    val plan: String,
    /** Qui sont les enfants (prénoms, âges, détails utiles). */
    val kids: String,
    /** Heure de déclenchement (epoch ms). */
    val triggerAtMillis: Long,
    /** Langue de l'appel. */
    val language: CallLanguage = CallLanguage.FR,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("characterId", characterId).put("plan", plan).put("kids", kids)
        .put("triggerAtMillis", triggerAtMillis)
        .put("language", language.code)

    companion object {
        fun fromJson(o: JSONObject) = CallPlan(
            characterId = o.getString("characterId"),
            plan = o.optString("plan", ""),
            kids = o.optString("kids", ""),
            triggerAtMillis = o.optLong("triggerAtMillis", 0L),
            language = CallLanguage.fromCode(o.optString("language", "fr")),
        )
    }
}

internal fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

internal fun List<Character>.toJsonArray(): JSONArray = JSONArray().also { a -> forEach { a.put(it.toJson()) } }

internal fun JSONArray.toCharacters(): List<Character> =
    (0 until length()).map { Character.fromJson(getJSONObject(it)) }

/** Personnages proposés au premier lancement (modifiables dans l'appli). */
object DefaultCharacters {
    val all = listOf(
        Character(
            id = SANTA_ID,
            name = "Père Noël",
            englishName = "Santa Claus",
            subtitle = "Mobile",
            personality = "Le Père Noël en personne. Voix grave, chaleureuse et posée, rit volontiers " +
                "(« Oh oh oh ! »). Il appelle depuis son atelier au Pôle Nord, entouré des lutins " +
                "et des rennes (Tornade, Furie, Rodolphe…). Bienveillant mais ferme quand il parle d'être sage.",
            pitch = SANTA_PITCH,
            speechRate = SANTA_RATE,
            preferMaleVoice = true,
        ),
        Character(
            id = "lutin",
            name = "Lutin Pomme-de-Pin",
            englishName = "Pinecone the Elf",
            subtitle = "Pôle Nord",
            personality = "Un lutin, assistant du Père Noël. Joyeux, un peu pressé, parle avec enthousiasme " +
                "de l'atelier, des jouets en préparation et du traîneau. Il note les enfants sages dans le grand cahier.",
            pitch = 1.15f,
            speechRate = 1.05f,
        ),
        Character(
            id = "petite-souris",
            name = "La Petite Souris",
            englishName = "the Little Tooth Mouse",
            subtitle = "Mobile",
            personality = "La Petite Souris qui récupère les dents de lait. Douce, discrète, un peu malicieuse. " +
                "Elle parle de sa maison dans un trou de mur et de sa collection de petites dents.",
            pitch = 1.1f,
            speechRate = 1.0f,
        ),
    )
}
