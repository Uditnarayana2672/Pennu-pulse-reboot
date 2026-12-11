package app.pennypulse.domain.affordability

import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.Commitments
import app.pennypulse.domain.behaviour.SpendKind
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import java.time.YearMonth

/** What one source produced, and what it had to assume. */
data class SourcedCommitments(val items: List<Commitment>, val assumptions: List<Assumption> = emptyList())

/** One place committed outflows come from (N7). Pure: it reads [AffordFacts] and the period [timeline] only. */
fun interface CommitmentsSource {
    fun commitments(
        facts: AffordFacts,
        timeline: List<PeriodSpan>,
    ): SourcedCommitments
}

/** P18 Debt schedules: EMIs until the last month; one-time and borrowed debts on their due date (N7, AF-E32, AF-E33, AF-E38, AF-E39). */
class DebtScheduleSource(private val schedule: DebtSchedule) : CommitmentsSource {
    override fun commitments(
        facts: AffordFacts,
        timeline: List<PeriodSpan>,
    ): SourcedCommitments {
        val items = mutableListOf<Commitment>()
        val assumptions = mutableListOf<Assumption>()
        for (category in facts.categories) {
            val position = category.debt ?: continue
            val detail = position.detail
            when (detail.type) {
                DebtType.EMI -> emis(category.id, detail, category.spentCurrent, facts.today, timeline, items)
                DebtType.BORROWED, DebtType.ONE_TIME -> {
                    val owed = schedule.remainingOwed(detail, position.spentSinceCreated).minor
                    val due = detail.dueOn
                    when {
                        owed <= 0L -> Unit
                        // AF-E33: a debt with no due date is shown as owed but not deducted (it is not scheduled).
                        due == null -> assumptions += Assumption(AssumptionCode.DEBT_NO_DATE, category.id)
                        else -> items += Commitment.Dated(
                            category.id,
                            CommitmentSource.ONE_TIME_DEBT,
                            owed,
                            "debt:${category.id}",
                            maxOf(due, facts.today),
                        )
                    }
                }
            }
        }
        return SourcedCommitments(items, assumptions)
    }

    private fun emis(
        categoryId: String,
        detail: app.pennypulse.domain.debt.DebtDetail,
        spentCurrent: Long,
        today: LocalDate,
        timeline: List<PeriodSpan>,
        out: MutableList<Commitment>,
    ) {
        val emi = detail.emiAmount?.minor ?: return
        timeline.forEachIndexed { index, span ->
            val position = schedule.emiPosition(detail, span, if (index == 0) Money(spentCurrent) else Money.ZERO)
            // What was already paid in the current period is in the balance; the oldest EMIs are the paid ones.
            position.dueDates.drop(position.paid).forEach { date ->
                if (detail.dueDay == null) {
                    out += Commitment.Undated(categoryId, CommitmentSource.DEBT_SCHEDULE, emi, "emi:$categoryId:$date", span.startsOn)
                } else {
                    // An EMI that fell due before today and is unpaid is overdue: it leaves today, never in the past.
                    out += Commitment.Dated(categoryId, CommitmentSource.DEBT_SCHEDULE, emi, "emi:$categoryId:$date", maxOf(date, today))
                }
            }
        }
    }
}

/** Fixed budget lines of categories without a Debt schedule: what is left this period, the plan in later ones (N7). Undated, so front-loaded. */
class BudgetCommittedSource(private val rules: BehaviourRules) : CommitmentsSource {
    override fun commitments(
        facts: AffordFacts,
        timeline: List<PeriodSpan>,
    ): SourcedCommitments {
        val items = mutableListOf<Commitment>()
        val plan = BudgetPlan(facts)
        for (category in facts.categories) {
            if (!isCommitted(category, rules) || category.debt != null || category.bucket == Bucket.EXCLUDED) continue
            timeline.forEachIndexed { index, span ->
                val amount =
                    if (index == 0) {
                        val line = plan.line(facts.periods.first().span, category.id)
                        ((line?.effective ?: 0L) - category.spentCurrent).coerceAtLeast(0L)
                    } else {
                        plan.limitFor(span, category.id)
                    }
                if (amount > 0L) {
                    items += Commitment.Undated(category.id, CommitmentSource.BUDGET_COMMITTED, amount, "fixed:${category.id}:${span.startsOn}", span.startsOn)
                }
            }
        }
        val assumptions = if (items.isEmpty()) emptyList() else listOf(Assumption(AssumptionCode.UNDATED_COMMITMENT))
        return SourcedCommitments(items, assumptions)
    }

    companion object {
        /** A category is committed when the app already treats it so (flexibility 1, a recurring row, a commitment template, DEBT or FUTURE). */
        fun isCommitted(
            category: CategoryFact,
            rules: BehaviourRules,
        ): Boolean =
            Commitments.isFixed(
                templateKey = category.templateKey,
                flexibility = category.flexibility,
                hasRecurring = category.hasRecurring,
                rules = rules,
                alreadyCommitted = category.bucket == Bucket.DEBT || category.bucket == Bucket.FUTURE || category.bucket == Bucket.EXCLUDED,
            ) ||
                category.kind == SpendKind.FIXED
    }
}

/** A card's outstanding balance on its payment day; no payment day = the current period (AF-E31). Cards stay dormant until an account is a card. */
class CardDueSource : CommitmentsSource {
    override fun commitments(
        facts: AffordFacts,
        timeline: List<PeriodSpan>,
    ): SourcedCommitments {
        val items = mutableListOf<Commitment>()
        val assumptions = mutableListOf<Assumption>()
        for (card in facts.accounts.filter { it.kind == AccountKind.CARD && it.balance < 0 }) {
            val owed = -card.balance
            val day = card.dueDay
            if (day == null) {
                items += Commitment.Undated(null, CommitmentSource.CARD_DUE, owed, "card:${card.id}", timeline.first().startsOn)
                assumptions += Assumption(AssumptionCode.CARD_NO_DUE_DAY, card.id)
            } else {
                var date = YearMonth.from(facts.today).atDay(day.coerceIn(1, YearMonth.from(facts.today).lengthOfMonth()))
                if (date.isBefore(facts.today)) {
                    val next = YearMonth.from(facts.today).plusMonths(1)
                    date = next.atDay(day.coerceIn(1, next.lengthOfMonth()))
                }
                items += Commitment.Dated(null, CommitmentSource.CARD_DUE, owed, "card:${card.id}", date)
            }
        }
        return SourcedCommitments(items, assumptions)
    }
}

/** Monthly items the user confirmed. One that matches a Debt schedule (same category, within the tolerance) is dropped as a duplicate (N7). */
class UserConfirmedSource(private val rules: AffordRules, private val horizonDays: Int) : CommitmentsSource {
    override fun commitments(
        facts: AffordFacts,
        timeline: List<PeriodSpan>,
    ): SourcedCommitments {
        val end = facts.today.plusDays(horizonDays.toLong())
        val items = facts.confirmed.filterNot { duplicatesDebt(facts, it) }.flatMap { monthly(facts.today, end, it) }
        return SourcedCommitments(items)
    }

    private fun duplicatesDebt(
        facts: AffordFacts,
        item: ConfirmedItem,
    ): Boolean =
        facts.categories.any { c ->
            c.id == item.categoryId && c.debt?.detail?.emiAmount?.let { within(it.minor, item.amount, rules.dedupToleranceBps) } == true
        }

    private fun monthly(
        today: LocalDate,
        end: LocalDate,
        item: ConfirmedItem,
    ): List<Commitment> {
        val day = item.dayOfMonth ?: return emptyList()
        val months = generateSequence(YearMonth.from(today)) { it.plusMonths(1) }.takeWhile { it.atDay(1) <= end }
        return months.map { it.atDay(day.coerceIn(1, it.lengthOfMonth())) }
            .filter { !it.isBefore(today) && !it.isAfter(end) && (item.endsOn == null || !it.isAfter(item.endsOn)) }
            .map { Commitment.Dated(item.categoryId, CommitmentSource.USER_CONFIRMED_RECURRING, item.amount, "confirmed:${item.label}:$it", it) }
            .toList()
    }
}

/** True when [a] and [b] differ by no more than [toleranceBps] of the larger one. */
internal fun within(
    a: Long,
    b: Long,
    toleranceBps: Int,
): Boolean = Math.abs(a - b) * 10_000L <= maxOf(a, b) * toleranceBps

/** N7 dedup: a pending To-review entry that matches a commitment due in the current period means that commitment is already paid. */
internal fun dropPaidByPending(
    items: List<Commitment>,
    pending: List<PendingExpense>,
    currentSpan: PeriodSpan,
    toleranceBps: Int,
): List<Commitment> {
    val remaining = items.toMutableList()
    for (entry in pending) {
        val match = remaining.firstOrNull { c ->
            c.categoryId != null && c.categoryId == entry.categoryId && within(c.amount, entry.amount, toleranceBps) && inSpan(c, currentSpan)
        }
        if (match != null) remaining.remove(match)
    }
    return remaining
}

private fun inSpan(
    c: Commitment,
    span: PeriodSpan,
): Boolean =
    when (c) {
        is Commitment.Dated -> c.date in span
        is Commitment.Undated -> c.periodStart in span
    }

/** The budget as the plan (AF-C12, AF26): a period's own limit, else the latest budget's limit for periods with no limits yet. */
class BudgetPlan(private val facts: AffordFacts) {
    private val latestWithLimits: BudgetPeriodFact? = facts.periods.filter { it.lines.isNotEmpty() }.maxByOrNull { it.span.startsOn }

    fun hasLimits(span: PeriodSpan): Boolean = facts.periods.any { it.span.id == span.id && it.lines.isNotEmpty() }

    fun line(
        span: PeriodSpan,
        categoryId: String,
    ): LimitLine? = facts.periods.firstOrNull { it.span.id == span.id }?.lines?.firstOrNull { it.categoryId == categoryId }

    /** The limit a category has in [span]: its own line (limit plus carried-in); a period with no limits uses the latest budget's limit. */
    fun limitFor(
        span: PeriodSpan,
        categoryId: String,
    ): Long =
        when {
            hasLimits(span) -> line(span, categoryId)?.effective ?: 0L
            else -> latestWithLimits?.lines?.firstOrNull { it.categoryId == categoryId }?.limit ?: 0L
        }

    /** True when [span] has no limits of its own and the latest budget stands in for it. */
    fun usesFallback(span: PeriodSpan): Boolean = !hasLimits(span) && latestWithLimits != null
}
