package app.pennypulse.core.data.affordability

import androidx.room.withTransaction
import app.pennypulse.core.data.budget.DEFAULT_FLEX
import app.pennypulse.core.data.budget.boardLimits
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.database.entity.CategoryEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.accounts.AccountBalanceCalculator
import app.pennypulse.domain.accounts.AccountMovement
import app.pennypulse.domain.accounts.BalanceObservation
import app.pennypulse.domain.affordability.AccountFact
import app.pennypulse.domain.affordability.AccountKind
import app.pennypulse.domain.affordability.AffordFacts
import app.pennypulse.domain.affordability.AffordFactsReader
import app.pennypulse.domain.affordability.BudgetPeriodFact
import app.pennypulse.domain.affordability.CaptureSample
import app.pennypulse.domain.affordability.CategoryFact
import app.pennypulse.domain.affordability.HistoryEntry
import app.pennypulse.domain.affordability.IncomeFacts
import app.pennypulse.domain.affordability.LimitLine
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.BehaviourRulesSource
import app.pennypulse.domain.behaviour.SpendKind
import app.pennypulse.domain.debt.DebtStore
import app.pennypulse.domain.debt.DebtTypeRules
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import org.json.JSONObject

/**
 * N5 over Room (LLD 24 §6): one read-only transaction that fills [AffordFacts] from accounts and their anchors, the budget limits of the
 * current and later periods, the last three completed periods' spending, the Debt schedules, the profile and Settings. Nothing is
 * written. The pure engine under `domain/affordability` never sees Room.
 *
 * What is not read yet, and why: open proposals (a captured expense not yet saved) are not parsed, so `pending` is empty; To-review rows
 * are real rows already in the balances. Goals and the emergency fund do not exist (P19 Phase 0, Q1). Confirmed fixed costs are stored
 * by part F's facts card.
 */
class RoomAffordFactsReader @Inject constructor(
    private val db: PennyDatabase,
    private val clock: Clock,
    private val debts: DebtStore,
    private val behaviour: BehaviourRulesSource = BehaviourRulesSource { BehaviourRules() },
) : AffordFactsReader {
    override suspend fun read(): PennyResult<AffordFacts> =
        db.withTransaction {
            val today = LocalDate.now(clock)
            val periods = db.budgetPeriodDao().all().sortedBy { it.startsOn }
            val spans = periods.map { PeriodSpan(it.id, LocalDate.parse(it.startsOn), LocalDate.parse(it.endsOn)) }
            val current = spans.firstOrNull { today in it } ?: return@withTransaction PennyResult.Err(PennyError.Unexpected(NO_PERIOD))
            val rules = behaviour.rules()
            val categories = db.categoryDao().allLive().associateBy { it.id }
            val limits = db.boardLimits(current.id, categories, rules = rules).associateBy { it.categoryId }
            val spent = db.txnDao().spentByCategory(current.id).associate { it.categoryId to it.spentMinor }
            val scheduled = debts.load().associateBy { it.detail.categoryId }
            val recurring = db.phase2().recurringCategoryIds().toSet()

            val categoryFacts = categories.values.filter { isSpendable(it) || it.id in limits }.map { c ->
                val line = limits[c.id]
                val bucket = line?.bucket ?: c.defaultBucket?.let(Bucket::parse) ?: Bucket.NEEDS
                val flexibility = line?.flexibility ?: DebtTypeRules.flexibilityFor(bucket, c.flexibility ?: DEFAULT_FLEX) ?: DEFAULT_FLEX
                CategoryFact(
                    id = c.id,
                    name = c.name,
                    bucket = bucket,
                    flexibility = flexibility,
                    templateKey = c.templateKey,
                    hasRecurring = c.id in recurring,
                    // The behaviour engine's kind is per-period history; the template list is its starting rule (LLD 23 §5.11).
                    kind = if (c.templateKey in rules.kinds.lumpyTemplates) SpendKind.LUMPY else null,
                    spentCurrent = spent[c.id] ?: 0L,
                    debt = scheduled[c.id],
                )
            }
            val periodFacts = periods.zip(spans).filter { (_, s) -> !s.endsOn.isBefore(current.startsOn) }.map { (p, s) ->
                BudgetPeriodFact(
                    s,
                    p.expectedIncomeMinor,
                    db.budgetLimitDao().forPeriod(p.id).map {
                        LimitLine(it.categoryId, it.limitMinor, it.carriedInMinor)
                    },
                )
            }
            val past = spans.filter { it.endsOn.isBefore(current.startsOn) }.sortedByDescending { it.startsOn }.take(HISTORY_PERIODS)
            val history = if (past.isEmpty()) emptyList() else historyOf(past)
            val profile = db.profileDao().get()

            PennyResult.Ok(
                AffordFacts(
                    today = today,
                    accounts = accountFacts(),
                    pending = emptyList(),
                    categories = categoryFacts,
                    periods = periodFacts,
                    pastPeriods = past,
                    history = history,
                    income = incomeFacts(profile?.monthlyIncomeMinor, profile?.monthStartDay ?: 1, current, categories, today),
                    capture = captureSamples(),
                    savedCushion = profile?.metadata?.let(::savedCushion),
                    dataDepthDays = db.txnDao().firstLiveDate()?.let { ChronoUnit.DAYS.between(LocalDate.parse(it), today).toInt().coerceAtLeast(0) } ?: 0,
                ),
            )
        }

    private fun isSpendable(c: CategoryEntity) =
        c.kind == "expense" && !c.isArchived && c.mergedIntoCategoryId == null && !(c.templateKey ?: "").startsWith("unaccounted_")

    private suspend fun historyOf(past: List<PeriodSpan>): List<HistoryEntry> =
        db.txnDao().between(past.minOf { it.startsOn }.toString(), past.maxOf { it.endsOn }.toString())
            .filter { it.isSpend() && it.categoryId != null }
            .map { HistoryEntry(it.categoryId!!, LocalDate.parse(it.occurredOnLocal), it.amountMinor) }

    private fun TxnEntity.isSpend() = direction == "out" && !isExcluded && !isAdjustment && transferRole == null

    private suspend fun accountFacts(): List<AccountFact> {
        val at = Instant.now(clock)
        return db.accountDao().allLive().filter { !it.isArchived }.map { a ->
            val anchors = db.balanceAnchorDao().forAccount(a.id)
            val balance = AccountBalanceCalculator.calculateAt(
                anchors.map { BalanceObservation(it.amountMinor, Instant.parse(it.observedAt)) },
                db.txnDao().forAccount(a.id).map {
                    AccountMovement(
                        it.amountMinor,
                        it.direction,
                        Instant.parse(it.occurredAt),
                        it.transferRole,
                        it.deletedAt != null,
                    )
                },
                at,
            )
            AccountFact(a.id, a.name, kindOf(a), balance, anchors.lastOrNull()?.observedOnLocal?.let(LocalDate::parse), a.dueDay)
        }
    }

    /** Cash, bank and wallet are spendable money; a liability is a card; anything else (investments, loans) is not money to spend. */
    private fun kindOf(a: AccountEntity): AccountKind =
        when {
            a.isLiability -> AccountKind.CARD
            a.type == "cash" -> AccountKind.CASH
            a.type == "wallet" -> AccountKind.WALLET
            a.type == "bank" -> AccountKind.BANK
            else -> AccountKind.ASSET
        }

    private suspend fun incomeFacts(
        monthly: Long?,
        salaryDay: Int,
        current: PeriodSpan,
        categories: Map<String, CategoryEntity>,
        today: LocalDate,
    ): IncomeFacts {
        val salaryIds = categories.values.filter { it.kind == "income" && it.templateKey == SALARY }.map { it.id }.toSet()
        fun TxnEntity.isSalary() = direction == "in" && categoryId in salaryIds && !isExcluded && !isRefund && deletedAt == null
        val received = db.txnDao().livePeriod(current.id).filter { it.isSalary() }.sumOf { it.amountMinor }
        val last = db.txnDao().between(today.minusDays(SALARY_LOOKBACK_DAYS).toString(), today.toString()).filter { it.isSalary() }
            .maxOfOrNull { it.occurredOnLocal }?.let(LocalDate::parse)
        return IncomeFacts(monthly, salaryDay, received, last)
    }

    /** Between the last two balance anchors of each money account: what was logged going out, and what the anchors say was not. */
    private suspend fun captureSamples(): List<CaptureSample> =
        db.accountDao().allLive().filter { !it.isArchived && kindOf(it) != AccountKind.CARD && kindOf(it) != AccountKind.ASSET }.flatMap { a ->
            val anchors = db.balanceAnchorDao().forAccount(a.id)
            val rows = db.txnDao().forAccount(a.id)
            anchors.zipWithNext().takeLast(CAPTURE_ANCHORS).mapNotNull { (before, after) ->
                val from = LocalDate.parse(before.observedOnLocal)
                val to = LocalDate.parse(after.observedOnLocal)
                val days = ChronoUnit.DAYS.between(from, to).toInt()
                if (days <= 0) return@mapNotNull null
                val logged = rows.filter {
                    it.isSpend() && LocalDate.parse(it.occurredOnLocal).let { d -> d.isAfter(from) && !d.isAfter(to) }
                }.sumOf { it.amountMinor }
                // gap = observed - estimated: negative means more left the account than was logged.
                CaptureSample(days, logged, (-(after.gapMinor ?: 0L)).coerceAtLeast(0L))
            }
        }

    /** Settings → cushion, saved by a later part in `profile.metadata` under `afford.cushionMinor` (no schema change, P19 Phase 0 Q1). */
    private fun savedCushion(metadata: String): Long? =
        runCatching { JSONObject(metadata).optJSONObject("afford")?.takeIf { it.has("cushionMinor") }?.getLong("cushionMinor") }.getOrNull()

    private companion object {
        const val NO_PERIOD = "afford_no_current_period"
        const val SALARY = "salary"
        const val HISTORY_PERIODS = 3
        const val SALARY_LOOKBACK_DAYS = 90L
        const val CAPTURE_ANCHORS = 2
    }
}
