package app.pennypulse.domain.affordability

import java.time.LocalDate

/** A change to the user's spending that makes a plan fit (N27). The optimiser is part C; part B only carries the shape. */
data class SpendingChange(val categoryId: String, val reduceBy: Long, val stop: Boolean = false)

/** Why an option is not safe or not eligible (N19). */
sealed interface FailReason {
    data class DropsBelowCushion(val date: LocalDate, val by: Long) : FailReason

    data object MissesDeadline : FailReason

    data object MethodNotAccepted : FailReason

    data object PartialNotAllowed : FailReason

    data class DebtLoadHigh(val loadBps: Int, val limitBps: Int) : FailReason

    /** [ceilingMinor] is the most extra cost the rule allows for this price: "look for one under ₹2,250 extra". */
    data class EmiTooCostly(val extra: Long, val ceilingMinor: Long) : FailReason

    data class RateTooHigh(val rateBps: Int, val limitBps: Int) : FailReason

    data class TenureTooLong(val months: Int, val maxMonths: Int) : FailReason

    /** G7: waiting is cheaper by [saves] and the user accepts paying in full. */
    data class WaitingIsCheaper(val saves: Long, val on: LocalDate) : FailReason

    data object CutNotAllowed : FailReason

    data object CardRevolving : FailReason
}

/** Things worth saying that don't make an option fail (G4 warn, G6, G7 note, AF25). */
sealed interface Warning {
    data class RateHigh(val rateBps: Int) : Warning

    /** G6: labelled no-cost, but the real total is above the price by [extra]. */
    data class NotTrulyNoCost(val extra: Long) : Warning

    /** G7 as a note: waiting until [on] would save [saves]. */
    data class WaitingWouldSave(val saves: Long, val on: LocalDate) : Warning

    /** The offer's monthly amount and rate disagree (AF-E86). */
    data object RateMonthlyMismatch : Warning
}

/** N20: whether a plan survives a late salary and dearer essentials. Both are run on their own; [passed] needs both to hold. */
data class StressResult(val passed: Boolean, val worstDate: LocalDate?, val shortfall: Long, val scenario: StressScenario?)

enum class StressScenario { SALARY_LATE, ESSENTIALS_UP, RATE_UP }

data class PlanOption(
    val method: Method,
    val payments: List<Payment>,
    val totalPaid: Long,
    val cuts: List<SpendingChange>,
    val lowestPoint: LowestPoint,
    val meetsDeadline: Boolean,
    val safe: Boolean,
    val stress: StressResult?,
    val failReasons: List<FailReason>,
    val offerId: String? = null,
    /** What the answer shows as the total: the guard total plus the default fee and GST when nothing was stated. */
    val totalShown: Long = totalPaid,
    val warnings: List<Warning> = emptyList(),
    /** The seller may not allow it ("Not sure"): shown as conditional, recommended only when nothing else works (AF-E45). */
    val conditional: Boolean = false,
    val effectiveRateBps: Int? = null,
    val assumptions: List<Assumption> = emptyList(),
    /** Evaluated with the cushion at zero (USE_CUSHION). */
    val usesCushion: Boolean = false,
) {
    /** Eligible: no rule (other than safety and the deadline) failed. */
    val eligible: Boolean
        get() = failReasons.none { it !is FailReason.DropsBelowCushion && it !is FailReason.MissesDeadline }

    val recommendable: Boolean get() = safe && eligible && method != Method.EMI_ENVELOPE && method != Method.NOT_RECOMMENDED

    /** A late salary or dearer essentials would take the plan under the cushion (N20). */
    val tight: Boolean get() = stress?.passed == false

    val firstPaymentDate: LocalDate? get() = payments.minOfOrNull { it.date }
}

enum class Status { AFFORDABLE_NOW, AFFORDABLE_WITH_PLAN, AFFORDABLE_LATER, NOT_AFFORDABLE }

/** One row of the envelope: the largest monthly payment that keeps the cushion, and what financing the whole price would cost at assumed rates. */
data class EnvelopeRow(val months: Int, val monthlyMax: Long, val extraAtRates: Map<Int, Long>)

/** N17 "EMI envelope": a shopping guide when the user has no offer. Never ranked, never "recommended". */
data class EmiEnvelope(val firstEmiOn: LocalDate, val rows: List<EnvelopeRow>)

/** Extra lines the answer needs (AF25). */
sealed interface DecisionNote {
    /** Paying in full is also safe today; the EMI costs [saving] more than paying in full (0 for a true no-cost offer). */
    data class FullPaymentAlsoSafe(val saving: Long) : DecisionNote

    /** An offer failed a guardrail; [ceilingMinor] is the most extra cost that would pass, when the rule is about cost. */
    data class OfferRejected(val offerId: String, val reasons: List<FailReason>, val ceilingMinor: Long?) : DecisionNote
}

data class Decision(
    val amountSafeToPay: Long,
    val status: Status,
    val chosen: PlanOption?,
    val options: List<PlanOption>,
    val earliestFullDate: LocalDate?,
    val confidence: Grade,
    val assumptions: List<Assumption>,
    val needs: List<NeedItem>,
    val emiEnvelope: EmiEnvelope?,
    /** The best safe option the user's accepted methods ruled out, when nothing accepted passes: the chip "Paying in full is safe from 1 Jan". */
    val alternative: PlanOption? = null,
    val notes: List<DecisionNote> = emptyList(),
    /** The best option that misses the deadline when none meets it (AF-E49: "safe from 5 Jan"). */
    val missedDeadline: PlanOption? = null,
)
