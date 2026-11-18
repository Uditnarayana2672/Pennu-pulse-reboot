package app.pennypulse.core.config

import app.pennypulse.domain.content.ContentItem
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.content.ContentType
import app.pennypulse.formats.ContentParser

/**
 * The content library in use (S4-C5, LLD 18 §1): the signed config's `content` section where it has valid items, and the copy bundled
 * in the app for every type where it has none. So a missing section, a bad section, or a section without insight wording never leaves a
 * slot empty, and a bad file never throws. The bundled copy is read once; the config can change at any time, so it is read each call.
 */
class ContentRepository(private val config: ConfigRepository, bundled: () -> String?) : ContentSource {
    private val fallback: List<ContentItem> by lazy { ContentParser.parseText(runCatching(bundled).getOrNull()) }

    override fun items(): List<ContentItem> {
        val fromConfig = ContentParser.parse(config.now().payload.content)
        return ContentType.entries.flatMap { type -> fromConfig.filter { it.type == type }.ifEmpty { fallback.filter { it.type == type } } }
    }
}
