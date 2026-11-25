package app.pennypulse.core.actions.budget

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.domain.budget.BoardLimit
import app.pennypulse.domain.budget.BoardUnbudgeted
import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.BudgetBoardBuilder
import app.pennypulse.domain.budget.LimitKey
import app.pennypulse.domain.budget.LimitSeed
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.budget.RolloverMode
import app.pennypulse.domain.budget.plan.Adjustment
import app.pennypulse.domain.budget.plan.BasisChoice
import app.pennypulse.domain.budget.plan.Strategy
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.settings.Profile
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** The budget skills' data gathering (LLD 22 §14.3): what counts, what is left out, which period is planned. */
class PlanReadsTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-18T08:00:00Z"), ZoneOffset.UTC)
    private fun span(id: String, from: String, to: String) = PeriodSpan(id, LocalDate.parse(from), LocalDate.parse(to))
    private val spans = listOf(
        span("p1", "2026-08-01", "2026-08-31"),
        span("p2", "2026-09-01", "2026-09-30"),
        span("p3", "2026-10-01", "2026-10-31"),
        span("p4", "2026-11-01", "2026-11-30"),
        span("p5", "2026-12-01", "2026-12-31"),
    )
    private var n = 0

    private fun txn(
        category: String?,
        day: String,
        r: Long,
        direction: String = "out",
        excluded: Boolean = false,
        note: String? = null,
        bucket: String? = "wants",
    ) = RecordTxn(
        "t${n++}", direction, null, Money(r * 100), LocalDate.parse(day), Instant.EPOCH, LocalDate.parse(day), Instant.EPOCH, "manual", excluded,
        category, category, null, bucket, note, "bank", "Bank", null, 1,
    )

    private fun entry(txn: RecordTxn, review: Boolean = false) = LedgerEntry(txn, spans.firstOrNull { txn.occurredOn in it }?.id, review)

    private val entries = listOf(
        entry(txn("food", "2026-10-02", 1_000)), entry(txn("food", "2026-10-05", 1_000)), entry(txn("food", "2026-10-09", 1_000)),
        entry(txn("food", "2026-10-12", 1_000)),
        entry(txn("food", "2026-10-15", 50_000, excluded = true)), // excluded from the budget: never counted
        entry(txn("food", "2026-10-16", 9_000), review = true), // still To review: never counted
        entry(txn("food", "2026-10-17", 7_000, direction = "transfer")), // a transfer: never counted
        entry(txn("pay", "2026-10-01", 80_000, direction = "in")), // income: never counted
        entry(txn("sink", "2026-10-03", 4_000, bucket = "excluded")), // the EXCLUDED bucket: never budgeted
    ) + listOf("2026-08-02", "2026-09-02", "2026-10-02", "2026-11-02").map { entry(txn("rent", it, 15_000, note = "Rent", bucket = "needs")) }

    private val ledger = object : LedgerReader {
        override suspend fun history() = LedgerHistory(spans, LocalDate.parse("2026-08-02"))

        override suspend fun entries(from: LocalDate, to: LocalDate) = entries.filter { it.txn.occurredOn in from..to }

        override suspend fun entry(id: String): LedgerEntry? = null
    }

    private fun limit(id: String, name: String, bucket: Bucket, flex: Int, r: Long, rollover: RolloverMode = RolloverMode.NONE) =
        BoardLimit(id, name, "i", bucket, flex, Money(r * 100), Money.ZERO, Money.ZERO, rollover)

    private fun board(period: PeriodSpan, limits: List<BoardLimit>, unbudgeted: List<BoardUnbudgeted>, income: Long = 0) = BoardView(
        period.id,
        period,
        closed = false,
        isCurrent = period.id == "p4",
        hasPrevious = true,
        hasNext = false,
        percentages = BucketPercentages.DEFAULT,
        model = BudgetBoardBuilder.build(period, LocalDate.parse("2026-11-18"), Money(income * 100), BucketPercentages.DEFAULT, limits, unbudgeted, false),
    )

    private val boards = mapOf(
        "p4" to board(
            spans[3],
            listOf(limit("food", "Food", Bucket.WANTS, 3, 9_000, RolloverMode.CARRY), limit("rent", "Rent", Bucket.NEEDS, 1, 15_000)),
            listOf(BoardUnbudgeted("fun", "Fun", "i", Money.ZERO)),
        ),
        "p5" to board(
            spans[4],
            emptyList(),
            listOf(
                BoardUnbudgeted("food", "Food", "i", Money.ZERO),
                BoardUnbudgeted("rent", "Rent", "i", Money.ZERO),
                BoardUnbudgeted("fun", "Fun", "i", Money.ZERO),
            ),
        ),
    )
    private val board = object : BudgetBoardReader {
        override fun observeBoard(periodId: String): Flow<BoardView?> = flowOf(boards[periodId])

        override suspend fun limitSeed(key: LimitKey): LimitSeed? = null
    }
    private val periods = object : PeriodNavigator {
        override suspend fun prepareCurrent() = "p4"

        override suspend fun previousPeriodId(fromId: String): String? = null

        override suspend fun nextPeriodId(fromId: String) = if (fromId == "p4") "p5" else null
    }
    private val profile = object : ProfileReader {
        override val profile: Flow<Profile?> = flowOf(Profile(monthlyIncomeMinor = 60_000_00))
    }

    @Test fun theNextPeriodIsPlannedFromWhatTheLastOneReallySpent() = runTest {
        val result = BudgetBasisAction(ledger, board, periods, profile, clock).run(BasisQuery(BasisChoice.LAST_PERIOD, PlanTarget.NEXT), ActionContext.MANUAL)
        val facts = assertIs<PennyResult.Ok<PlanningFacts>>(result).value
        assertEquals("p5", facts.targetPeriod.id)
        assertFalse(facts.targetHasLimits)
        val food = facts.basis.rows.first { it.categoryId == "food" }
        assertEquals(Money(4_000_00), food.spent) // 4 x 1,000: the excluded, To review and transfer entries are not counted
        assertEquals(Money(9_000_00), food.currentLimit) // the limit it has now, since next month has none yet
        assertEquals(RolloverMode.CARRY, food.rollover)
        assertEquals(Money(60_000_00), facts.basis.income) // the profile, since next month has no expected income yet
    }

    @Test fun theExcludedBucketIsNeverACategoryToPlanAndABillIsFixed() = runTest {
        val facts = assertIs<PennyResult.Ok<PlanningFacts>>(
            BudgetBasisAction(ledger, board, periods, profile, clock).run(BasisQuery(BasisChoice.LAST_PERIOD, PlanTarget.NEXT), ActionContext.MANUAL),
        ).value
        assertEquals(setOf("food", "fun", "rent"), facts.categories.map { it.id }.toSet())
        assertTrue(facts.categories.first { it.id == "rent" }.fixed)
        assertFalse(facts.categories.first { it.id == "food" }.fixed)
        assertEquals(listOf("rent"), facts.recurring.map { it.categoryId })
        assertFalse(facts.basis.rows.first { it.categoryId == "fun" }.hasHistory)
    }

    @Test fun suggestLimitsComputesOneRoundedLimitPerCategoryWithHistoryAndNoneForTheRest() = runTest {
        val result = SuggestLimitsAction(ledger, board, periods, profile, clock).run(
            SuggestQuery(BasisChoice.LAST_PERIOD, PlanTarget.NEXT, Strategy.SAME_AS_BASIS, listOf(Adjustment.Keep("rent"))),
            ActionContext.MANUAL,
        )
        val suggestion = assertIs<PennyResult.Ok<SuggestResult>>(result).value.suggestion
        assertEquals(listOf("Food", "Rent"), suggestion.rows.map { it.name })
        // Food carries over, so it keeps the 9,000 it has; Rent was told to keep its 15,000.
        assertEquals(Money(9_000_00), suggestion.rows.first { it.name == "Food" }.limit)
        assertEquals(Money(15_000_00), suggestion.rows.first { it.name == "Rent" }.limit)
        assertEquals(listOf("Fun"), suggestion.noHistory)
    }

    @Test fun anUnknownNextPeriodIsNotFoundNotACrash() = runTest {
        val noNext = object : PeriodNavigator by periods {
            override suspend fun nextPeriodId(fromId: String): String? = null
        }
        val result = BudgetBasisAction(ledger, board, noNext, profile, clock).run(BasisQuery(BasisChoice.LAST_PERIOD, PlanTarget.NEXT), ActionContext.MANUAL)
        assertEquals(PennyResult.Err(PennyError.NotFound), result)
    }

    @Test fun recurringDetectorListsTheBillsByCategory() = runTest {
        val report = assertIs<PennyResult.Ok<RecurringReport>>(
            RecurringDetectorAction(ledger, board, periods, profile, clock).run(Unit, ActionContext.MANUAL),
        ).value
        assertEquals(listOf("rent"), report.items.map { it.categoryId })
        assertEquals(Money(15_000_00), report.items.single().typical)
    }
}
