package app.pennypulse.formats

import kotlinx.serialization.Serializable

/**
 * Playbook file, workflow format v2 (LLD 22 §6.1, P16a part D). Opening steps run by code; then the cloud agent may add reads, ask,
 * propose and revise the rest of the plan within the limits below. Playbooks ship in the signed config's own `playbooks` section, so a
 * phone that predates v2 never sees them and keeps running the v1 file of the same id from `workflows`. A v1 file is read as a v2
 * playbook by [Playbooks.fromV1]; the v1 runner is unchanged and still answers every v1 file.
 *
 * Deviations from the LLD sketch: `featureKey` (not `feature`) and a flat `examples` list, both as in v1, so one shortlist and one gate
 * serve both formats; `format` is the new marker because `version` already means "this file's own revision".
 */
@Serializable
data class PlaybookFile(
    val format: Int = Playbooks.FORMAT,
    val id: String,
    val version: Int = 1,
    val minAppVersion: String = "",
    val featureKey: String = "workflows",
    val goal: String = "",
    val returns: String = "",
    val examples: List<String> = emptyList(),
    val slots: List<PlaybookSlot> = emptyList(),
    val open: List<PlaybookStep> = emptyList(),
    val agent: PlaybookAgent = PlaybookAgent(),
    val answer: PlaybookAnswer = PlaybookAnswer(),
)

/** [resolve] names a code resolver that fills the slot from the user's data before anyone is asked (LLD 22 §7.4). */
@Serializable
data class PlaybookSlot(
    val name: String,
    val type: String,
    val required: Boolean = false,
    val default: String? = null,
    val resolve: String? = null,
    val ask: String? = null,
)

/** One opening step: [action] is a read tool id; `$slot` arguments take the slot's value. Ids are `r1`, `r2`, ... in order. */
@Serializable
data class PlaybookStep(val id: String, val action: String, val args: Map<String, String> = emptyMap())

@Serializable
data class PlaybookAgent(
    /** `none` (template only), `explain` (one turn writes the answer) or `investigate` (may add reads). */
    val mode: String = Playbooks.MODE_EXPLAIN,
    val extraTools: List<String> = emptyList(),
    val maxExtraSteps: Int = 3,
    val mayAsk: Boolean = false,
    val mayPropose: List<String> = emptyList(),
    val mayRevisePlan: Boolean = false,
    val knowledge: List<String> = emptyList(),
    val guidance: String = "",
)

@Serializable
data class PlaybookAnswer(
    /** Content-library key used when the agent cannot run (offline, no uses left, cloud down). */
    val template: String? = null,
    val visual: VisualTemplate? = null,
    /** Kept so v1 and v2 files keep loading. When [shape] is set the shape's own word range applies instead. */
    val maxWords: Int = 120,
    /** The response shape of the answer (LLD 24 §21.7): one of [Playbooks.SHAPES]. Replaces [maxWords]. */
    val shape: String? = null,
    val followups: List<String> = emptyList(),
)

object Playbooks {
    const val FORMAT = 2
    const val MODE_NONE = "none"
    const val MODE_EXPLAIN = "explain"
    const val MODE_INVESTIGATE = "investigate"

    val MODES = setOf(MODE_NONE, MODE_EXPLAIN, MODE_INVESTIGATE)

    /** The response shapes an `answer.shape` may name (LLD 24 §21.7). The phone's `Shape` enum has the same keys (a test keeps them equal). */
    val SHAPES = setOf("quick_fact", "verdict", "diagnosis", "plan", "comparison", "heads_up", "progress", "tough_moment")

    /** The code resolvers a slot may name (LLD 22 §7.4). The phone implements them; an unknown name makes the file unusable. */
    val RESOLVERS = setOf("over_pace_categories", "top_categories", "default_period", "default_account", "last_entries", "profile_income")

    /** v1 step arguments whose tool-card name differs (`compare_months` periodA/periodB). Every other v1 name is already the card's. */
    private val V1_ARG_NAMES = mapOf("periodA" to "period_a", "periodB" to "period_b")

    /** A v1 file read as a v2 playbook: its steps open it, it explains when it had an instruction, and it may do nothing else. */
    fun fromV1(file: WorkflowFile): PlaybookFile = PlaybookFile(
        format = FORMAT,
        id = file.id,
        version = file.version,
        minAppVersion = file.minAppVersion,
        featureKey = file.featureKey,
        goal = file.explain.instruction.orEmpty(),
        returns = "",
        examples = file.examples,
        slots = file.slots.map { PlaybookSlot(it.name, it.type, required = false, default = it.default) },
        open = file.steps.mapIndexed { index, step -> PlaybookStep("r${index + 1}", step.action, step.args.mapKeys { (key, _) -> V1_ARG_NAMES[key] ?: key }) },
        agent = PlaybookAgent(
            mode = if (file.explain.instruction != null) MODE_EXPLAIN else MODE_NONE,
            guidance = file.explain.instruction.orEmpty(),
        ),
        answer = PlaybookAnswer(template = file.explain.template, visual = file.visual),
    )
}

object PlaybookValidator {
    /** Every problem; never throws. [knownReads] are the read tool ids; [knownWrites] the write actions a playbook may propose. */
    fun validate(file: PlaybookFile, knownReads: Set<String>, knownWrites: Set<String>): List<Problem> = buildList {
        if (file.format != Playbooks.FORMAT) add(Problem("format", "not_format_2"))
        if (file.id.isBlank()) add(Problem("id", "empty"))
        if (file.version < 1) add(Problem("version", "version_below_1"))
        if (file.open.isEmpty()) add(Problem("open", "no_open_steps"))
        if (file.open.map { it.id } != file.open.indices.map { "r${it + 1}" }) add(Problem("open", "step_ids_must_be_r1_to_rN"))
        val slotNames = file.slots.map { it.name }
        if (slotNames.distinct().size != slotNames.size) add(Problem("slots", "duplicate_slot"))
        file.open.forEachIndexed { i, step ->
            if (step.action !in knownReads) add(Problem("open[$i].action", "unknown_read"))
            step.args.values.filter { it.startsWith("$") }.forEach { ref ->
                if (ref.drop(1) !in slotNames) add(Problem("open[$i].args", "unknown_slot"))
            }
        }
        file.slots.forEachIndexed { i, slot ->
            if (SlotType.parse(slot.type) == null) add(Problem("slots[$i].type", "unknown_slot_type"))
            if (slot.resolve != null && slot.resolve !in Playbooks.RESOLVERS) add(Problem("slots[$i].resolve", "unknown_resolver"))
        }
        if (file.agent.mode !in Playbooks.MODES) add(Problem("agent.mode", "unknown_mode"))
        file.agent.extraTools.forEach { if (it !in knownReads) add(Problem("agent.extraTools", "unknown_read")) }
        file.agent.mayPropose.forEach { if (it !in knownWrites) add(Problem("agent.mayPropose", "unknown_write")) }
        if (file.agent.maxExtraSteps !in 0..MAX_EXTRA_STEPS) add(Problem("agent.maxExtraSteps", "out_of_range"))
        if (file.agent.mayPropose.isNotEmpty() && file.agent.mode != Playbooks.MODE_INVESTIGATE) add(Problem("agent.mode", "propose_needs_investigate"))
        if (file.answer.template.isNullOrBlank()) add(Problem("answer.template", "template_required"))
        file.answer.shape?.let { if (it !in Playbooks.SHAPES) add(Problem("answer.shape", "unknown_shape")) }
    }

    /** Parse then validate. Malformed JSON is a problem in the list, not an exception. */
    fun parseAndValidate(json: String, knownReads: Set<String>, knownWrites: Set<String>): List<Problem> {
        val file = try {
            FormatJson.decodeFromString(PlaybookFile.serializer(), json)
        } catch (_: kotlinx.serialization.SerializationException) {
            return listOf(Problem("$", "malformed"))
        } catch (_: IllegalArgumentException) {
            return listOf(Problem("$", "malformed"))
        }
        return validate(file, knownReads, knownWrites)
    }

    private const val MAX_EXTRA_STEPS = 6
}
