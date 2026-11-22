package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.workflow.WorkflowSource
import app.pennypulse.core.config.ConfigRepository
import app.pennypulse.formats.FormatJson
import app.pennypulse.formats.WorkflowFile
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray

/**
 * The `workflows` section of the signed config in use (PP-D59, S7-C9): an array of workflow files (format v1). A file that does not
 * parse is skipped on its own, never a crash; whether a parsed file can run is the library's call. No section, no workflows: the
 * starting workflows ship on the test channel only in step 7, and nothing is bundled in the app (P13 part F answer 4).
 */
class ConfigWorkflows(private val config: ConfigRepository) : WorkflowSource {
    override fun files(): List<WorkflowFile> {
        val list = config.now().payload.workflows as? JsonArray ?: return emptyList()
        return list.take(MAX_FILES).mapNotNull { element ->
            try {
                FormatJson.decodeFromJsonElement(WorkflowFile.serializer(), element)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    private companion object {
        const val MAX_FILES = 200
    }
}
