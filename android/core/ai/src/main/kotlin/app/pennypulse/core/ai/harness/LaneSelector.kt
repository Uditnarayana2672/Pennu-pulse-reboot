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

    /**
     * [afford] is what the router knows about the phone for affordability (LLD 24 §3): with it, an affordability question that is not T0
     * goes to `afford_purchase`; without it, or on a phone that can't run that playbook, everything stays on `can_i_spend`.
     */
    fun resolve(segment: Segment, input: PreparedInput, previous: String?, afford: AffordRoute? = null): Segment {
        val text = segment.words.mapNotNull { input.words.getOrNull(it)?.text }.joinToString(" ")
        val setup = segment.fields as? SegmentFields.Setup
        val question = segment.fields as? SegmentFields.Question
        val amounts = input.amounts.filter { it.words.first in segment.words && !it.computed }
        val deadline = input.dates.firstOrNull { it.words.first in segment.words }
        val strength = PaymentHints.strength(text)
        val affordTarget = affordTarget(afford, question, text, amounts.singleOrNull()?.value?.minor, deadline != null, strength)
        val id = when {
            affordTarget != null -> affordTarget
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
            id == AffordRouting.PLAYBOOK -> affordSlots(amounts.single().id, deadline?.id, PaymentHints.slot(text))
            id == "can_i_spend" && amounts.size == 1 -> mapOf("amount" to SlotValue.Id(amounts.single().id))
            id == previous && PERIOD.matches(text.trim()) -> mapOf("period" to SlotValue.Id("last"))
            else -> emptyMap()
        }
        val fields = (question ?: SegmentFields.Question(id)).copy(workflowId = id, slots = question?.slots.orEmpty() + slots)
        return segment.copy(intent = Intent.QUESTION, fields = fields)
    }

    private fun affordSlots(
        amountId: String,
        deadlineId: String?,
        emi: String?,
    ): Map<String, SlotValue> = buildMap {
        put("amount", SlotValue.Id(amountId))
        deadlineId?.let { put("deadline", SlotValue.Id(it)) }
        emi?.let { put("emi", SlotValue.Id(it)) }
    }

    private fun affordTarget(
        route: AffordRoute?,
        question: SegmentFields.Question?,
        text: String,
        amountMinor: Long?,
        hasDeadline: Boolean,
        strength: app.pennypulse.domain.affordability.PaymentStrength,
    ): String? {
        if (route == null || !route.available || question == null || amountMinor == null) return null
        val affordable = question.workflowId in AFFORD_WORKFLOWS || question.workflowId == null && AFFORD.containsMatchIn(text)
        return if (affordable) AffordRouting.target(route, amountMinor, hasDeadline, strength) else null
    }

    private val AFFORD_WORKFLOWS = setOf("can_i_spend", AffordRouting.PLAYBOOK)

    fun policyReply(text: String): HarnessEvent.Replied {
        val plans = Regex("""plan|refund|subscription|pricing|रिफंड|सदस्यता|प्लान""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        val link = if (plans) Chip("Open plans", ChipAction.Open("plans")) else Chip("Open Settings", ChipAction.Open("settings"))
        return HarnessEvent.Replied("I can’t answer that yet.", listOf(link))
    }

    fun policyOnly(text: String) = POLICY.containsMatchIn(text) && !PERSONAL.containsMatchIn(text)

    private val POLICY =
        Regex(
            """(?<![\p{L}\p{M}])(गोपनीयता|रिफंड|सदस्यता|privacy|refunds?|subscription|pricing|paid plan|free plan|pro plan)(?![\p{L}\p{M}])""",
            RegexOption.IGNORE_CASE,
        )
    private val PERSONAL = Regex("""(?<![\p{L}\p{M}])(खर्च|बजट|आय|spending|spent|budget|balance|income)(?![\p{L}\p{M}])""", RegexOption.IGNORE_CASE)

    fun affordability(text: String) = AFFORD.containsMatchIn(text)

    private val PLAN = Regex("""(?:plan|suggest|decide|based on|bana do|बनाओ)""", RegexOption.IGNORE_CASE)
    private val AFFORD = Regex("""(?:too much|can i afford|can i spend|बहुत ज्यादा)""", RegexOption.IGNORE_CASE)
    private val PERIOD = Regex("""(?:and |what about )?(?:last month|last period)\s*[?]?""", RegexOption.IGNORE_CASE)
    const val LOW = 500
    const val HIGH = 800
}
