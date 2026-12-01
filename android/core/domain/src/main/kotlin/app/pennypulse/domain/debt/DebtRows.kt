package app.pennypulse.domain.debt

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import java.time.YearMonth

/** The word on a Debt row's right-hand side, and what the second line says (P18, Udit's wording of 2 Dec). */
enum class DebtTag {
    /** An existing Debt category with no schedule: "Add details". */
    ADD_DETAILS,

    /** Everything due in the period is logged. */
    PAID,

    /** Something is logged, less than is due. */
    PART_PAID,

    /** Nothing logged and the due date is still ahead (or the debt is owed with no date passed). */
    DUE,

    /** An EMI past its due date with nothing logged. Never "overdue": the bank may have auto-debited. */
    NOT_LOGGED,

    /** Borrowed or one-time money past its due date with something still owed. */
    OVERDUE,

    /** The last EMI is behind, or nothing is owed. Offers Archive. */
    FINISHED,

    /** A debt that puts no limit on this period, only a line ("₹12,000 owed to Asha"). */
    NONE,
}

/**
 * One row of the Budget page's Debt section. Pure data; the screen turns it into words. Which fields matter depends on [type]:
 * EMI: [due], [paid], [nextDue], [emisLeft], [lastMonth]. Borrowed and one-time: [remaining], [counterparty], [dueOn].
 */
data class DebtRow(
    val categoryId: String,
    val name: String,
    val icon: String,
    val type: DebtType?,
    val tag: DebtTag,
    val due: Money = Money.ZERO,
    val paid: Money = Money.ZERO,
    val nextDue: LocalDate? = null,
    val emisLeft: Int = 0,
    val lastMonth: YearMonth? = null,
    val remaining: Money = Money.ZERO,
    val counterparty: String? = null,
    val dueOn: LocalDate? = null,
)

/** A Debt category as the Budget page knows it: the category, its schedule if any, and what was logged to it. */
data class DebtCategoryFacts(
    val categoryId: String,
    val name: String,
    val icon: String,
    val position: DebtPosition?,
    /** What was logged to it inside the viewed period. */
    val spentInPeriod: Money,
    /** The period holds a limit row for it. A closed period lists only these. */
    val hasLimit: Boolean,
)

/** Builds the Debt section (P18, Phase 3). Pure: [today] is passed in, the maths is [DebtSchedule]'s. */
object DebtRows {
    fun build(
        schedule: DebtSchedule,
        span: PeriodSpan,
        today: LocalDate,
        closed: Boolean,
        categories: List<DebtCategoryFacts>,
    ): List<DebtRow> =
        categories
            .filter { !closed || it.hasLimit }
            .map { row(schedule, span, today, closed, it) }
            .sortedWith(compareBy<DebtRow> { it.tag == DebtTag.FINISHED }.thenBy { it.name.lowercase() })

    private fun row(
        schedule: DebtSchedule,
        span: PeriodSpan,
        today: LocalDate,
        closed: Boolean,
        c: DebtCategoryFacts,
    ): DebtRow {
        val position = c.position ?: return DebtRow(c.categoryId, c.name, c.icon, null, DebtTag.ADD_DETAILS)
        val detail = position.detail
        val finished = !closed && schedule.isFinished(detail, position.spentSinceCreated, today)
        return when (detail.type) {
            DebtType.EMI -> emi(schedule, span, today, c, detail, finished)
            DebtType.BORROWED, DebtType.ONE_TIME -> owed(schedule, today, c, detail, position, finished)
        }
    }

    private fun emi(
        schedule: DebtSchedule,
        span: PeriodSpan,
        today: LocalDate,
        c: DebtCategoryFacts,
        detail: DebtDetail,
        finished: Boolean,
    ): DebtRow {
        val emi = detail.emiAmount ?: Money.ZERO
        val p = schedule.emiPosition(detail, span, c.spentInPeriod)
        val due = Money(emi.minor * p.dueDates.size)
        // A last EMI that is not logged yet is still owed: the row says so until it is (EMIs left counts it), and only then Finished.
        val tag = when {
            finished && p.left == 0 -> DebtTag.FINISHED
            p.dueDates.isEmpty() -> DebtTag.NONE
            p.paid >= p.dueDates.size -> DebtTag.PAID
            p.paid > 0 -> DebtTag.PART_PAID
            p.nextUnpaid?.isBefore(today) == true -> DebtTag.NOT_LOGGED
            else -> DebtTag.DUE
        }
        return DebtRow(
            c.categoryId, c.name, c.icon, DebtType.EMI, tag, due = due, paid = c.spentInPeriod, nextDue = p.nextUnpaid,
            emisLeft = p.left, lastMonth = detail.lastDueMonth,
        )
    }

    private fun owed(
        schedule: DebtSchedule,
        today: LocalDate,
        c: DebtCategoryFacts,
        detail: DebtDetail,
        position: DebtPosition,
        finished: Boolean,
    ): DebtRow {
        val remaining = schedule.remainingOwed(detail, position.spentSinceCreated)
        val due = detail.dueOn
        val tag = when {
            finished -> DebtTag.FINISHED
            due != null && today.isAfter(due) -> DebtTag.OVERDUE
            !c.hasLimit -> DebtTag.NONE
            c.spentInPeriod.minor > 0L -> DebtTag.PART_PAID
            else -> DebtTag.DUE
        }
        return DebtRow(
            c.categoryId, c.name, c.icon, detail.type, tag, paid = c.spentInPeriod, remaining = remaining,
            counterparty = detail.counterparty, dueOn = due,
        )
    }
}
