package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.playbook.PlaybookSource
import app.pennypulse.core.config.ConfigRepository
import app.pennypulse.formats.FormatJson
import app.pennypulse.formats.PlaybookFile
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray

/**
 * The `playbooks` section of the signed config in use (workflow format v2, P16a part D). A file that does not parse is skipped on its
 * own, never a crash; whether a parsed file can run is the library's call. A phone from before v2 never reads this section.
 */
class ConfigPlaybooks(private val config: ConfigRepository) : PlaybookSource {
    override fun files(): List<PlaybookFile> {
        val list = config.now().payload.playbooks as? JsonArray ?: return emptyList()
        return list.take(MAX_FILES).mapNotNull { element ->
            try {
                FormatJson.decodeFromJsonElement(PlaybookFile.serializer(), element)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    private companion object {
        const val MAX_FILES = 100
    }
}
