package app.pennypulse.formats

import kotlinx.serialization.Serializable

/**
 * Workflow file format v1 (LLD 08 §4, LLD 21 §10.3). Linear steps only; branching lives inside actions, never in the file (H12).
 * The P13 changes keep the format version: [Slot.type] was always a string and now has a known set ([SlotType], R7), and
 * [Explain.template] is a content-library key (R6). Types and validation only; the runner lives in :core:ai.
 */
@Serializable
data class WorkflowFile(
    val id: String,
    val version: Int,
    val minAppVersion: String = "",
    val featureKey: String = "workflows",
    val examples: List<String> = emptyList(),
    val slots: List<Slot> = emptyList(),
    val steps: List<Step> = emptyList(),
    val explain: Explain = Explain(),
    val visual: VisualTemplate? = null,
)

@Serializable
data class Slot(val name: String, val type: String, val default: String? = null) {
    /** Null when this build does not know the type: the workflow is then not offered (it needs a newer app). */
    val slotType: SlotType? get() = SlotType.parse(type)
}

/** The slot types this build can fill from an understanding (PP-D103 R7). The file stores [stored]. */
enum class SlotType(val stored: String) {
    PERIOD("Period"),
    CATEGORY("Category"),
    ACCOUNT("Account"),
    AMOUNT("Amount"),
    WORDS("Words"),
    COUNT("Count"),
    DIRECTION("Direction"),
    ;

    companion object {
        fun parse(stored: String): SlotType? = entries.firstOrNull { it.stored == stored }
    }
}

@Serializable data class Step(val action: String, val args: Map<String, String> = emptyMap())

/**
 * How a workflow answers. [template] is a content-library key (for example `tmpl.savings_month`), resolved per language from the
 * signed config's `content` section, English when the language has none (PP-D103 R6). [instruction] asks the cloud for a written
 * explanation instead (an "E" workflow, LLD 21 §10.5).
 */
@Serializable data class Explain(val instruction: String? = null, val template: String? = null)

/** A visual spec to fill from step results; the numbers always come from the steps, never from the file. */
@Serializable
data class VisualTemplate(val kind: VisualKind, val title: String = "", val unit: String? = null, val seriesFrom: List<String> = emptyList())

object WorkflowValidator {
    /** Returns every problem; never throws. [knownActions] are the action names (and aliases) the catalogue resolves. */
    fun validate(file: WorkflowFile, knownActions: Set<String>): List<Problem> = buildList {
        if (file.id.isBlank()) add(Problem("id", "empty"))
        if (file.version < 1) add(Problem("version", "version_below_1"))
        if (file.steps.isEmpty()) add(Problem("steps", "no_steps"))
        file.steps.forEachIndexed { i, step ->
            if (step.action !in knownActions) add(Problem("steps[$i].action", "unknown_action"))
        }
        file.slots.forEachIndexed { i, slot ->
            if (slot.slotType == null) add(Problem("slots[$i].type", "unknown_slot_type"))
        }
    }

    /** Parse then validate. Malformed JSON is a problem in the list, not an exception. */
    fun parseAndValidate(json: String, knownActions: Set<String>): List<Problem> {
        val file = try {
            FormatJson.decodeFromString(WorkflowFile.serializer(), json)
        } catch (_: kotlinx.serialization.SerializationException) {
            return listOf(Problem("$", "malformed"))
        } catch (_: IllegalArgumentException) {
            return listOf(Problem("$", "malformed"))
        }
        return validate(file, knownActions)
    }
}
