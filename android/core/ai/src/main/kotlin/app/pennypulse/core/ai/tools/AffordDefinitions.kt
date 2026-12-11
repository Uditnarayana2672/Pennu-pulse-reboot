package app.pennypulse.core.ai.tools

import app.pennypulse.core.actions.affordability.AffordAnswer
import app.pennypulse.domain.affordability.Decision
import app.pennypulse.domain.affordability.FailReason
import app.pennypulse.domain.affordability.LayeredReport
import app.pennypulse.domain.affordability.PlanOption
import app.pennypulse.domain.affordability.ReportSection
import app.pennypulse.domain.affordability.ReportValue
import app.pennypulse.domain.money.Money
import kotlinx.serialization.json.JsonPrimitive

/*
 * Tool cards of the affordability skills (LLD 24 §13, LLD 22 §8.2 "returns" style, P19 part D). The engine's verdict, dates, counts and
 * ratios reach the model as facts; every amount is a reference the phone fills (AF-C1, AF-C9). The phone's own complete answer, built from
 * the layered report with the same references, rides on the result (see AffordLocal) and is shown with no model call.
 */

/** The layered report with every amount already swapped for its reference, plus what the chat needs to route follow-ups. */
class AffordLocal(val answer: AffordAnswer, val report: LayeredReport)

private val amountArg = textArg("amount", "Amount candidate id of what the user wants to pay", required = true)
private val deadlineArg = textArg("deadline", "Date candidate id the money is needed by, or this_month")
private val itemArg = textArg("item", "The user's own words for what it is")
private val typeArg = textArg(
    "type",
    "What kind of payment it is",
    "purchase",
    choices = listOf("purchase", "travel", "education", "family_transfer", "debt_repayment", "investment", "housing", "emergency", "recurring", "other"),
)
private val kindArg = textArg(
    "item_kind",
    "What the item is, for how long an EMI may run",
    "unknown",
    choices = listOf("phone", "laptop", "appliance_furniture", "two_wheeler", "car", "travel", "clothes_events_gifts", "medical", "education", "unknown"),
)
private val emiArg = textArg(
    "emi",
    "How firmly the user talks about EMI: considering (any options), only (EMI only) or excluded (no EMI)",
    choices = listOf("considering", "only", "excluded"),
)
private val partialArg = textArg("partial", "Whether paying in parts is acceptable", choices = listOf("yes", "no"))

private val offerArgs = listOf(
    textArg("emi_amount", "Amount candidate id of the offer's monthly EMI"),
    integerArg("emi_months", "Number of EMIs in the offer", 0, 0, 120),
    textArg("emi_first", "Date candidate id of the first EMI"),
    textArg("emi_down", "Amount candidate id of the down payment"),
    integerArg("emi_rate_bps", "The offer's yearly rate in basis points, 0 when not said", 0, 0, 6_000),
    textArg("emi_type", "What the seller calls it", choices = listOf("no_cost", "with_interest")),
    textArg("emi_paid_by", "Who runs the EMI", choices = listOf("credit_card", "finance_company", "debit_card")),
    textArg("emi_fee", "Amount candidate id of the processing fee when stated"),
)

private val loanArgs = listOf(
    integerArg("loan_months", "Months of a loan for the purchase, 0 when there is none", 0, 0, 120),
    integerArg("loan_rate_bps", "The loan's yearly rate in basis points", 0, 0, 6_000),
    ToolArgument("loan_floating", "boolean", "The rate can change", JsonPrimitive(false)),
    textArg("loan_down", "Amount candidate id of the down payment"),
    textArg("loan_starts", "Date candidate id of the first repayment, after a study break"),
)

private val requestArgs = listOf(amountArg, deadlineArg, itemArg, typeArg, kindArg, emiArg, partialArg) + offerArgs + loanArgs

private val scenarioArgs = listOf(
    textArg("wait_until", "What if: pay on this date candidate id instead"),
    textArg("extra_income", "What if: an extra amount candidate id arrives"),
    textArg("extra_income_on", "What if: the date candidate id the extra income arrives"),
    integerArg("months", "What if: this many EMIs instead, 0 to leave it", 0, 0, 120),
    textArg("down_payment", "What if: this amount candidate id down"),
)

private fun commonFields() = listOf(
    text("status", "AFFORDABLE_NOW, AFFORDABLE_WITH_PLAN, AFFORDABLE_LATER or NOT_AFFORDABLE"),
    text("method", "How to pay, from the chosen option; none when nothing is safe"),
    text("tier", "T1 standard or T2 large"),
    text("grade", "Confidence A to D"),
    money("safe_today", "The most that can be paid today and still keep the cushion"),
    date("full_date", "The earliest date paying in full is safe, with no method preference"),
    count("needs", "Facts still worth confirming: the dialogue planner asks, never the model"),
)

private fun waterfallFields() = listOf(
    money("open", "Money in the accounts today"),
    money("commitments", "Fixed payments before the binding day"),
    money("spending", "Usual spending before the binding day"),
    money("cushion", "The cushion kept"),
    money("free", "Free money on the binding day, the lowest point"),
    date("until", "The binding day"),
)

private fun optionRows() = listOf(
    text("option", "Method of this option"),
    money("total", "Total this option pays"),
    money("extra", "What it adds to the price"),
    money("lowest", "Lowest balance on the way"),
    date("lowest_date", "Day of the lowest balance"),
    text("risk", "safe, tight (a late salary breaks it) or unsafe"),
    flag("eligible", "No guardrail failed"),
    text("why", "The first guardrail that failed, when one did"),
)

internal fun affordDefinitions(): Map<String, ToolDefinition> = mapOf(
    "afford_check" to answerDefinition(
        "The verdict for a payment the user is considering: safe today, when paying in full fits, every way to pay with its cost and risk",
        requestArgs,
    ),
    "afford_scenario" to answerDefinition(
        "The same check with one change tried (wait until a date, an extra income, a different EMI length or down payment)",
        requestArgs + scenarioArgs,
    ),
    "offer_check" to answerDefinition(
        "An EMI offer the user quoted, checked against debt load, extra cost, rate and tenure, with what it really costs",
        requestArgs,
    ),
    "emi_envelope" to definition<AffordAnswer>(
        Toolset.BUDGETS,
        "The largest monthly payment that keeps the cushion, per number of months, for a shopper with no offer yet",
        requestArgs.take(7),
        fields = commonFields(),
        rows = listOf(count("months", "Number of months"), money("monthly", "Largest safe monthly payment")),
        fact = "Safe today {safe_today}",
        empty = "Nothing safe to finance",
        maxRows = 8,
    ) { a ->
        common(a)
        a.decision.emiEnvelope?.rows?.filter { it.monthlyMax > 0 }?.forEach { row("months" to it.months, "monthly" to Money(it.monthlyMax)) }
        empty = a.decision.emiEnvelope?.rows?.none { it.monthlyMax > 0 } != false
        local(a)
    },
    "cut_plan" to definition<AffordAnswer>(
        Toolset.BUDGETS,
        "The fewest spending cuts that make paying in full safe by the date, flexible categories first",
        requestArgs.take(7),
        fields = commonFields() + listOf(
            money("freed", "What the cuts free"),
            money("gap", "What is still missing after the cuts, none when it fits"),
            date("safe_by", "The earliest safe date with the cuts"),
        ),
        rows = listOf(text("category", "Category to trim"), money("reduce_by", "Trim a month by this much")),
        fact = "Cuts free {freed}",
        empty = "No cut would help",
        maxRows = 5,
    ) { a ->
        common(a)
        val cut = a.cut
        field("freed" to cut?.let { Money(it.freed) }, "gap" to cut?.gap?.takeIf { it > 0 }?.let(::Money), "safe_by" to cut?.safeBy)
        cut?.changes?.forEach { c ->
            row("category" to (a.state.categories.firstOrNull { it.id == c.categoryId }?.name ?: c.categoryId), "reduce_by" to Money(c.reduceBy))
        }
        empty = cut == null || cut.changes.isEmpty()
        local(a)
    },
)

private fun answerDefinition(
    purpose: String,
    args: List<ToolArgument>,
) = definition<AffordAnswer>(
    Toolset.BUDGETS,
    purpose,
    args,
    fields = commonFields() + waterfallFields(),
    rows = optionRows(),
    fact = "Safe today {safe_today}",
    empty = "Nothing to check",
    maxRows = 6,
) { a ->
    common(a)
    val w = a.pack.waterfall
    field(
        "open" to w?.let { Money(it.open) },
        "commitments" to w?.let { Money(it.commitmentsTotal) },
        "spending" to w?.let { Money(it.spending) },
        "cushion" to w?.let { Money(it.cushion) },
        "free" to w?.let { Money(it.free) },
        "until" to w?.upTo,
    )
    a.decision.options.forEachIndexed { i, o ->
        val r = a.pack.rows[i]
        row(
            "option" to o.method.name.lowercase(),
            "total" to Money(o.totalShown),
            "extra" to Money(r.extraCost),
            "lowest" to Money(o.lowestPoint.headroom + a.state.cushion.amount),
            "lowest_date" to o.lowestPoint.date,
            "risk" to r.risk.name.lowercase(),
            "eligible" to o.eligible,
            "why" to why(o),
        )
    }
    empty = a.decision.options.isEmpty()
    local(a)
}

private fun Projection.common(a: AffordAnswer) {
    val d: Decision = a.decision
    field(
        "status" to d.status.name,
        "method" to (d.chosen?.method?.name?.lowercase() ?: "none"),
        "tier" to a.tier.name,
        "grade" to d.confidence.name,
        "safe_today" to Money(d.amountSafeToPay),
        "full_date" to d.earliestFullDate,
        "needs" to d.needs.size,
    )
}

/** Swaps every amount of the report for its reference, so the text built from it can go through the same fill as any other answer. */
private fun Projection.local(a: AffordAnswer) {
    var n = 0
    fun mask(s: ReportSection): ReportSection = s.copy(
        values = s.values.mapValues { (name, v) ->
            if (v is ReportValue.Money) ReportValue.Text(moneyRef("rep.m${n++}_$name", Money(v.minor))) else v
        },
        parts = s.parts.mapValues { mask(it.value) },
        rows = s.rows.map(::mask),
    )
    afford = AffordLocal(a, LayeredReport(a.report.sections.map(::mask)))
}

private fun why(o: PlanOption): String? = when (o.failReasons.firstOrNull()) {
    null -> null
    is FailReason.DropsBelowCushion -> "below_cushion"
    FailReason.MissesDeadline -> "misses_deadline"
    FailReason.MethodNotAccepted -> "method_not_accepted"
    FailReason.PartialNotAllowed -> "partial_not_allowed"
    is FailReason.DebtLoadHigh -> "debt_load"
    is FailReason.EmiTooCostly -> "too_costly"
    is FailReason.RateTooHigh -> "rate_too_high"
    is FailReason.TenureTooLong -> "tenure_too_long"
    is FailReason.WaitingIsCheaper -> "waiting_is_cheaper"
    FailReason.CutNotAllowed -> "cut_not_allowed"
    FailReason.CardRevolving -> "card_revolving"
}
