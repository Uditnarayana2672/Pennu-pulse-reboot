package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.context.AgentLane
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SetupKind
import app.pennypulse.domain.ai.SlotValue

/** The router owns writes and templates. Only question segments may enter a model loop. */
object LaneSelector {
    fun select(intent: Intent, playbook: Boolean, template: Boolean, confidence: Int?, policy: Boolean = false): AgentLane = when {
        intent in setOf(Intent.CHITCHAT, Intent.NOT_A_LOG, Intent.OUT_OF_SCOPE, Intent.UNCLEAR) || policy -> AgentLane.L0
        intent != Intent.QUESTION -> AgentLane.L1
        confidence != null && confidence < LOW -> AgentLane.L3
        playbook -> AgentLane.L2
        template -> AgentLane.L1
        else -> AgentLane.L3
    }

    fun resolve(segment: Segment, input: PreparedInput, previous: String?): Segment {
        val text = segment.words.mapNotNull { input.words.getOrNull(it)?.text }.joinToString(" ")
        val setup = segment.fields as? SegmentFields.Setup
        val question = segment.fields as? SegmentFields.Question
        val amounts = input.amounts.filter { it.words.first in segment.words && !it.computed }
        val id = when {
            setup?.kind in setOf(
                SetupKind.SET_LIMIT,
                SetupKind.COPY_LAST_MONTH,
            ) &&
                setup?.amountId == null &&
                amounts.isEmpty() &&
                PLAN.containsMatchIn(text) -> "plan_budget"
            question?.workflowId == "can_i_spend" && question.slots["amount"] == null && amounts.size == 1 -> "can_i_spend"
            question?.workflowId != null -> return segment
            question != null && amounts.size == 1 && AFFORD.containsMatchIn(text) -> "can_i_spend"
            question != null && previous != null && PERIOD.matches(text.trim()) -> previous
            else -> return segment
        }
        val slots = when {
            id == "can_i_spend" && amounts.size == 1 -> mapOf("amount" to SlotValue.Id(amounts.single().id))
            id == previous && PERIOD.matches(text.trim()) -> mapOf("period" to SlotValue.Id("last"))
            else -> emptyMap()
        }
        val fields = (question ?: SegmentFields.Question(id)).copy(workflowId = id, slots = question?.slots.orEmpty() + slots)
        return segment.copy(intent = Intent.QUESTION, fields = fields)
    }

    fun affordability(text: String) = AFFORD.containsMatchIn(text)

    private val PLAN = Regex("""(?:plan|suggest|decide|based on|bana do|बनाओ)""", RegexOption.IGNORE_CASE)
    private val AFFORD = Regex("""(?:too much|can i afford|can i spend|बहुत ज्यादा)""", RegexOption.IGNORE_CASE)
    private val PERIOD = Regex("""(?:and |what about )?(?:last month|last period)\s*[?]?""", RegexOption.IGNORE_CASE)
    const val LOW = 500
    const val HIGH = 800
}
