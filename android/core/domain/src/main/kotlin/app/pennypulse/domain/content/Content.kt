package app.pennypulse.domain.content

import java.time.Instant

enum class ContentType(val key: String) {
    QUOTE("quote"),
    INSIGHT_TEXT("insight_text"),
    TIP("tip"),

    /** A fixed answer or reply line, keyed by its situation (for example `tmpl.savings_month`), one item per language (P13 part F). */
    TEMPLATE("template"),
    ;

    companion object {
        fun fromKey(key: String?): ContentType? = entries.firstOrNull { it.key == key }
    }
}

enum class ContentTone(val key: String) {
    ENCOURAGING("encouraging"),
    CAUTIONARY("cautionary"),
    CELEBRATORY("celebratory"),
    REFLECTIVE("reflective"),
    ;

    companion object {
        fun fromKey(key: String?): ContentTone? = entries.firstOrNull { it.key == key }
    }
}

/**
 * One piece of content from the library (LLD 18 §1, content format v1): a quote, the wording of an insight, or a tip. [situations] say
 * when it fits (`small_leaks`, `pace_over`, ...); [tone] is required for a quote; [source] is the attribution and is required for a
 * quote (FC-119: nothing is published without it). [body] of an insight may hold `{placeholders}` that the phone fills in.
 */
data class ContentItem(
    val id: String,
    val type: ContentType,
    val lang: String,
    val situations: List<String>,
    val tone: ContentTone?,
    val body: String,
    val source: String?,
)

/** Port: the library in use, from the signed config with the copy bundled in the app as the fallback (S4-C5). Never empty for a type, never throws. */
fun interface ContentSource {
    fun items(): List<ContentItem>
}

/** Port: the user's language code ("en", "hi"); items in it are preferred, English is the fallback (LLD 18 §2, FC-123). */
fun interface ContentLanguage {
    fun code(): String
}

/** Port: when content was last shown (`content_shown`), for rotation and the 30-day no-repeat (LLD 18 §2). */
interface ContentHistory {
    /** Content id to the last time it was shown, for [type]. */
    suspend fun lastShown(type: ContentType): Map<String, Instant>

    suspend fun record(id: String, type: ContentType, at: Instant)
}
