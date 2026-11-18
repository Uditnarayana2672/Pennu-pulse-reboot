package app.pennypulse.formats

import app.pennypulse.domain.content.ContentItem
import app.pennypulse.domain.content.ContentTone
import app.pennypulse.domain.content.ContentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** `tags` of one item: when it fits (`situation`) and how it sounds (`tone`). More tag kinds (trigger, ...) are ignored until needed. */
@Serializable
data class ContentTagsFile(val situation: List<String> = emptyList(), val tone: String? = null)

/** One item as written in the file (content format v1, LLD 18 §1): `{id, type, lang, tags, body, source}`. */
@Serializable
data class ContentItemFile(
    val id: String = "",
    val type: String = "",
    val lang: String = "en",
    val tags: ContentTagsFile = ContentTagsFile(),
    val body: String = "",
    val source: String? = null,
)

/**
 * The `content` section (content format v1): `{"version": 1, "items": [...]}`. Reading never throws and never returns a half-valid
 * item (P9-C6, S4-C5): a section that is not version 1 gives nothing, and a bad item is skipped on its own, so the rest still
 * applies and the app falls back to its bundled copy only where nothing valid is left.
 *
 * An item is valid when it has a unique id, a known type (a future type such as `lesson` is ignored, not an error), a language, a
 * non-blank body of at most [MAX_BODY] characters and at least one situation. A quote also needs a known tone and a source: nothing
 * is published without its attribution (FC-119).
 */
object ContentParser {
    const val VERSION = 1
    const val MAX_ITEMS = 2_000
    const val MAX_BODY = 400

    fun parse(section: JsonElement?): List<ContentItem> {
        val root = section as? JsonObject ?: return emptyList()
        if ((root["version"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull != VERSION) return emptyList()
        val raw = root["items"] as? JsonArray ?: return emptyList()
        val seen = HashSet<String>()
        return raw.asSequence().take(MAX_ITEMS).mapNotNull(::item).filter { seen.add(it.id) }.toList()
    }

    /** Reads the section out of a whole file's text, e.g. the copy bundled in the app: `{"version": 1, "items": [...]}`. */
    fun parseText(text: String?): List<ContentItem> =
        try {
            text?.let { parse(FormatJson.parseToJsonElement(it).jsonObject) } ?: emptyList()
        } catch (_: SerializationException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }

    private fun item(element: JsonElement): ContentItem? {
        val file = try {
            FormatJson.decodeFromJsonElement<ContentItemFile>(element)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        val type = ContentType.fromKey(file.type) ?: return null
        val tone = file.tags.tone?.let { ContentTone.fromKey(it) ?: return null }
        val situations = file.tags.situation.map { it.trim() }.filter { it.isNotEmpty() }
        val body = file.body.trim()
        val source = file.source?.trim()?.ifEmpty { null }
        val valid = file.id.isNotBlank() &&
            file.lang.isNotBlank() &&
            body.isNotEmpty() &&
            body.length <= MAX_BODY &&
            situations.isNotEmpty() &&
            (type != ContentType.QUOTE || (tone != null && source != null))
        return if (valid) ContentItem(file.id.trim(), type, file.lang.trim().lowercase(), situations, tone, body, source) else null
    }
}
