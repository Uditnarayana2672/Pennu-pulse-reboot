package app.pennypulse.core.ai.response

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * The signed config's `voice` section (LLD 24 §21.15, docs/formats/config.md): `banned.<lang>` phrase lists, `exemplars.<shape>.<lang>`,
 * `lengths.<shape>` ({min, max} words) and `shapes.<playbook>` (the playbook to shape table). Read key by key and leniently: a missing
 * or invalid value keeps the shipped default, and config can add banned phrases but never remove the built-in ones.
 */
data class VoiceSettings(
    val banned: Map<String, List<String>> = emptyMap(),
    val exemplars: Map<String, List<ExemplarLibrary.Exemplar>> = emptyMap(),
    val lengths: Map<Shape, IntRange> = emptyMap(),
    val shapes: Map<String, Shape> = emptyMap(),
) {
    fun bannedFor(language: String): List<String> = (Banned.defaults(language) + banned[language.replace("hi-Latn", "hinglish")].orEmpty()).distinct()

    fun library(): ExemplarLibrary = ExemplarLibrary().with(exemplars)

    fun range(shape: Shape): IntRange = lengths[shape] ?: (shape.min..shape.max)

    companion object {
        private const val MAX_PHRASES = 100
        private const val MAX_EXEMPLARS = 3
        private const val MAX_WORDS = 1000

        fun from(section: JsonElement?): VoiceSettings {
            val root = section as? JsonObject ?: return VoiceSettings()
            val banned = (root["banned"] as? JsonObject).orEmpty().mapNotNull { (lang, list) ->
                (list as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content?.trim()?.takeIf(String::isNotEmpty) }
                    ?.take(MAX_PHRASES)?.let { lang to it }
            }.toMap()
            val exemplars = buildMap {
                (root["exemplars"] as? JsonObject).orEmpty().forEach { (shape, byLang) ->
                    val s = Shape.of(shape) ?: return@forEach
                    (byLang as? JsonObject).orEmpty().forEach { (lang, list) ->
                        val items = (list as? JsonArray).orEmpty().mapNotNull { e ->
                            val o = e as? JsonObject ?: return@mapNotNull null
                            fun text(k: String) = (o[k] as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content?.takeIf(String::isNotBlank)
                            ExemplarLibrary.Exemplar(text("question") ?: return@mapNotNull null, text("brief") ?: "", text("answer") ?: return@mapNotNull null)
                        }.take(MAX_EXEMPLARS)
                        if (items.isNotEmpty()) put(ExemplarLibrary.key(s, lang), items)
                    }
                }
            }
            val lengths = buildMap {
                (root["lengths"] as? JsonObject).orEmpty().forEach { (shape, range) ->
                    val s = Shape.of(shape) ?: return@forEach
                    val o = range as? JsonObject ?: return@forEach
                    val min = (o["min"] as? JsonPrimitive)?.intOrNull
                    val max = (o["max"] as? JsonPrimitive)?.intOrNull
                    if (min != null && max != null && min in 1..max && max <= MAX_WORDS) put(s, min..max)
                }
            }
            val shapes = buildMap {
                (root["shapes"] as? JsonObject).orEmpty().forEach { (playbook, shape) ->
                    Shape.of((shape as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content)?.let { put(playbook, it) }
                }
            }
            return VoiceSettings(banned, exemplars, lengths, shapes)
        }
    }
}
