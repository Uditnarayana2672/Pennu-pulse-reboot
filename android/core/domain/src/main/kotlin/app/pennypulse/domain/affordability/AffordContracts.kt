package app.pennypulse.domain.affordability

import app.pennypulse.domain.model.Bucket
import java.time.LocalDate

/** What the user wants to buy or pay (LLD 24 §5). All money is minor units; dates are in the user's zone. */
enum class RequestType { PURCHASE, TRAVEL, EDUCATION, FAMILY_TRANSFER, DEBT_REPAYMENT, INVESTMENT, HOUSING, EMERGENCY, RECURRING, OTHER }

enum class Cadence { WEEKLY, MONTHLY, YEARLY }

/** A yes, a no, or "not said". */
enum class Tri { YES, NO, UNKNOWN }

enum class Method { FULL_NOW, WAIT_FULL, PARTIAL, EMI_OFFER, EMI_ENVELOPE, CARD_FLOAT, CUTS, USE_CUSHION, NOT_RECOMMENDED }

/** What the item is, for the tenure-versus-useful-life rule (G5). Mapped from the category by config in a later part; UNKNOWN until then. */
enum class ItemKind { PHONE, LAPTOP, APPLIANCE_FURNITURE, TWO_WHEELER, CAR, TRAVEL, CLOTHES_EVENTS_GIFTS, MEDICAL, EDUCATION, UNKNOWN }

enum class OfferType { NO_COST, WITH_INTEREST, UNKNOWN }

enum class PaidBy { CREDIT_CARD, FINANCE_COMPANY, DEBIT_CARD, UNKNOWN }

enum class Mode { INTERACTIVE, SILENT }

/**
 * An EMI offer the user quoted (N25). [monthlyMinor] and [rateBps] are what the offer says; either may be missing. [feeMinor] is the
 * processing fee only when the user or the offer stated it (an unstated fee is never charged to the guardrails, Q0).
 */
data class EmiOffer(
    val id: String,
    val months: Int,
    val monthlyMinor: Long? = null,
    val downPaymentMinor: Long = 0L,
    val firstEmiOn: LocalDate? = null,
    val rateBps: Int? = null,
    val type: OfferType = OfferType.UNKNOWN,
    val paidBy: PaidBy = PaidBy.UNKNOWN,
    val feeMinor: Long? = null,
    val cashbackMinor: Long = 0L,
) {
    init {
        require(months in 1..MAX_MONTHS) { "afford_offer_months" }
    }

    companion object {
        const val MAX_MONTHS = 120
    }
}

/** A user-stated what-if ("bonus of ₹20,000 on 15 Mar"). It is never part of the base case (N9). */
data class ScenarioEvent(val date: LocalDate, val amount: Long, val label: String)

data class AffordRequest(
    val amount: Long,
    val itemWords: String? = null,
    val categoryId: String? = null,
    val bucket: Bucket = Bucket.WANTS,
    val itemKind: ItemKind = ItemKind.UNKNOWN,
    val type: RequestType = RequestType.PURCHASE,
    val recurringEvery: Cadence? = null,
    val deadline: LocalDate? = null,
    val priceLater: Long? = null,
    val offers: List<EmiOffer> = emptyList(),
    val partialAllowed: Tri = Tri.UNKNOWN,
    val methodsAccepted: Set<Method>? = null,
    val mode: Mode = Mode.INTERACTIVE,
    val scenario: List<ScenarioEvent> = emptyList(),
    /** A long loan for the purchase; the engine turns it into one more offer (LLD 24 §7.2). */
    val loan: LoanTerms? = null,
) {
    init {
        require(amount > 0) { "afford_amount_positive" }
        require(recurringEvery == null || type == RequestType.RECURRING) { "afford_recurring_type" }
    }
}

enum class AccountKind { BANK, CASH, WALLET, CARD, ASSET }

/** One account's share of the opening position. */
data class AccountPart(val accountId: String, val name: String, val balance: Long)

enum class CushionSource {
    /** The user's saved cushion (Settings). */
    SAVED,

    /** The emergency-fund goal's saved amount is the cushion. */
    EMERGENCY_FUND,

    /** One month of committed plus essential spending; confidence drops one grade. */
    DEFAULT,

    /** An emergency request is evaluated with no cushion (N11); the kept cushion is reported separately. */
    EMERGENCY_ZERO,
}

data class Cushion(val amount: Long, val source: CushionSource)

data class IncomeEvent(val date: LocalDate, val amount: Long, val ref: String)

enum class CommitmentSource { DEBT_SCHEDULE, BUDGET_COMMITTED, CARD_DUE, ONE_TIME_DEBT, USER_CONFIRMED_RECURRING }

/**
 * One outflow the user has already committed to (N7). Dated ones fall on their date; an undated one is front-loaded to its
 * period's salary event (today for the current period), which is never optimistic (AF7).
 */
sealed interface Commitment {
    val categoryId: String?
    val source: CommitmentSource
    val amount: Long
    val ref: String

    data class Dated(
        override val categoryId: String?,
        override val source: CommitmentSource,
        override val amount: Long,
        override val ref: String,
        val date: LocalDate,
    ) : Commitment

    data class Undated(
        override val categoryId: String?,
        override val source: CommitmentSource,
        override val amount: Long,
        override val ref: String,
        val periodStart: LocalDate,
    ) : Commitment
}

enum class EventKind { SALARY, COMMITMENT, SPENDING, UNLOGGED, REQUEST, SCENARIO }

/** A signed cash movement on one day: positive in, negative out. */
data class CashEvent(val date: LocalDate, val amount: Long, val kind: EventKind, val ref: String, val dated: Boolean)

/** Money set aside for a goal (N10). Goals are deferred in P19, so this list is empty until they exist. */
data class Reservation(val id: String, val name: String, val amount: Long, val isEmergencyFund: Boolean = false, val linkedToPurchase: Boolean = false)

/** A category as the cut optimiser sees it: how flexible it is and what it is called. */
data class CutCandidate(val id: String, val name: String, val flexibility: Int)

/** A credit card account: what it owes and its payment day (card float, N18). Dormant until an account is a card (Q7). */
data class CardInfo(val accountId: String, val dueDay: Int?, val owed: Long)

enum class FactKind { BALANCE, SALARY }

data class FactFreshness(val fact: FactKind, val ageDays: Int?, val stale: Boolean)

enum class AssumptionCode(val gradeDrop: Int) {
    DEFAULT_CUSHION(1),
    UNDATED_COMMITMENT(1),
    CAPTURE_RESIDUAL(1),
    STALE_BALANCE(1),
    NO_INCOME(2),
    NO_BUDGET_OR_HISTORY(3),
    THIN_HISTORY(0),
    SALARY_NOT_RECEIVED(1),
    DEBT_NO_DATE(0),
    CARD_NO_DUE_DAY(1),

    /** About an offer, not the user's facts: listed in the answer, never lowers the grade. */
    DEFAULT_FEE(0),
    ASSUMED_CARD_RATE(0),
    RANGE_UPPER_BOUND(0),
    DEADLINE_IN_PAST(0),
    APPROXIMATE_AMOUNT(0),

    /** A fact the value-of-information test showed cannot change the answer: the safer value was used and nothing was asked (§7.3). */
    VOI_SKIPPED(0),

    /** A fact that does matter but was not asked (cap reached, silent mode, or "Not sure"): the safer value was used (AF-E93). */
    NOT_ASKED(1),
}

/** Something the engine assumed because it did not know; it lowers the confidence and the report lists it. */
data class Assumption(val code: AssumptionCode, val detail: String? = null)

enum class Grade {
    A,
    B,
    C,
    D,
    ;

    fun drop(steps: Int): Grade = entries[(ordinal + steps).coerceIn(0, D.ordinal)]

    companion object {
        /**
         * AF13: A when nothing is estimated; B for one estimated fact (a default cushion, an undated commitment, an old balance); C for
         * thin history, a low capture rate or two estimates; D when a required fact (income, fixed costs) is missing.
         */
        fun from(assumptions: List<Assumption>): Grade {
            val codes = assumptions.map { it.code }
            val estimates = assumptions.count { it.code.gradeDrop > 0 }
            return when {
                AssumptionCode.NO_INCOME in codes || AssumptionCode.NO_BUDGET_OR_HISTORY in codes -> D
                AssumptionCode.THIN_HISTORY in codes || AssumptionCode.CAPTURE_RESIDUAL in codes || estimates >= 2 -> C
                estimates == 1 -> B
                else -> A
            }
        }
    }
}

enum class NeedKind {
    CONFIRM_BALANCE,
    CONFIRM_SALARY_AMOUNT,
    CONFIRM_SALARY_DAY,
    ASK_INCOME,
    ASK_FIXED_COSTS,
    CONFIRM_COMMITMENTS,
    ASK_UNTRACKED,
    ASK_CARD_DUE,
    ASK_IS_EMI,
}

/** How the engine says "I can't be sure without this". The dialogue layer turns it into an ask; the engine never asks (§5). */
data class NeedItem(val kind: NeedKind, val required: Boolean = false, val reason: String? = null)

/** One category's expected spending in one period, kept so the insight pack can say where the money goes. */
data class PeriodSpending(val spanStart: LocalDate, val spanEnd: LocalDate, val firstDay: LocalDate, val byCategory: Map<String, Long>) {
    val total: Long get() = byCategory.values.sum()
}

/** A category running ahead of its plan this period: the insight pack's "over-pace" line. */
data class OverPace(val categoryId: String, val projected: Long, val effectiveLimit: Long)

/**
 * The expected variable spending (N8). [periods] are the amounts still to spend, one entry per budget period from the
 * current one on; [residualPerDay] is the unlogged-spending add-on.
 */
data class SpendingModel(
    val periods: List<PeriodSpending>,
    val residualPerDay: Long,
    val overPace: List<OverPace>,
    /** Periods that had no limits of their own and used the latest budget as the plan (AF26). */
    val planFallbackPeriods: List<LocalDate>,
    /** NEEDS categories with flexibility 2..3: the stress test's "essentials +10%" (N20). */
    val essentialIds: Set<String> = emptySet(),
) {
    /** Daily outflows for day 0 (= [today]) to day [days], inclusive. A period's amount is spread evenly; the remainder goes to its first days. */
    fun dailyOutflows(today: LocalDate, days: Int): LongArray {
        val out = LongArray(days + 1)
        for (period in periods) {
            val total = period.total
            val length = java.time.temporal.ChronoUnit.DAYS.between(period.firstDay, period.spanEnd).toInt() + 1
            if (total <= 0 || length <= 0) continue
            val base = total / length
            val extra = (total % length).toInt()
            val offset = java.time.temporal.ChronoUnit.DAYS.between(today, period.firstDay).toInt()
            for (i in 0 until length) {
                val day = offset + i
                if (day < 0 || day > days) continue
                out[day] += base + if (i < extra) 1 else 0
            }
        }
        if (residualPerDay > 0) for (d in 0..days) out[d] += residualPerDay
        return out
    }
}

/** Everything the engine reads, rebuilt once per request (N5). */
data class FinancialState(
    val today: LocalDate,
    val opening: Long,
    val openingParts: List<AccountPart>,
    val cushion: Cushion,
    /** What the cushion is when kept; equals [cushion] except for an emergency, where [cushion] is zero. */
    val cushionKept: Cushion,
    val income: List<IncomeEvent>,
    val commitments: List<Commitment>,
    val spending: SpendingModel,
    val reserved: List<Reservation>,
    val freshness: List<FactFreshness>,
    val dataDepthDays: Int,
    val dataVersion: Long,
    val assumptions: List<Assumption>,
    val needs: List<NeedItem>,
    /** The length of one pay cycle in days (N15, N17). */
    val payCycleDays: Int,
    /** Monthly take-home: the profile income, else this period's expected income (G2's denominator). */
    val monthlyTakeHome: Long = 0L,
    /** What the existing Debt schedules take in a month (G2's numerator, before this EMI). */
    val monthlyDebt: Long = 0L,
    val cards: List<CardInfo> = emptyList(),
    /** What the user's categories look like to the cut optimiser (N27). */
    val categories: List<CutCandidate> = emptyList(),
) {
    val grade: Grade get() = Grade.from(assumptions)
}
