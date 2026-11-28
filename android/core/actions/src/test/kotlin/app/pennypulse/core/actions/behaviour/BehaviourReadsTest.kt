package app.pennypulse.core.actions.behaviour

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FramePeriod
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.LimitKey
import app.pennypulse.domain.budget.LimitSeed
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryStats
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** P17 part C: the skills read the slice from the existing ports, cache the profile until a write, and say which year a day is. */
class BehaviourReadsTest {
    private fun d(s: String) = LocalDate.parse(s)

    private val nov = PeriodSpan("nov", d("2026-11-01"), d("2026-11-30"))
    private val oct = PeriodSpan("oct", d("2026-10-01"), d("2026-10-31"))
    private val clock = Clock.fixed(Instant.parse("2026-11-27T10:00:00Z"), ZoneOffset.UTC)
    private val txns = mutableListOf<LedgerEntry>()
    private val reads = mutableListOf<Pair<LocalDate, LocalDate>>()

    private fun spend(date: String, rupees: Long, id: String = "t$date$rupees") {
        val day = d(date)
        txns += LedgerEntry(
            RecordTxn(
                id, "out", null,
                Money.rupees(
                    rupees,
                ),
                day, Instant.EPOCH, day, Instant.EPOCH, "manual", false, "food", "Food", null, "WANTS", null, null, null, null, 1,
            ),
            null,
            false,
        )
    }

    private val ledger = object : LedgerReader {
        override suspend fun history() = LedgerHistory(listOf(oct, nov), txns.minOfOrNull { it.txn.occurredOn })

        override suspend fun entries(from: LocalDate, to: LocalDate): List<LedgerEntry> {
            reads += from to to
            return txns.filter { it.txn.occurredOn in from..to }
        }

        override suspend fun entry(id: String) = null
    }
    private val board = object : BudgetBoardReader {
        override fun observeBoard(periodId: String): Flow<BoardView?> = flowOf(null)

        override suspend fun limitSeed(key: LimitKey): LimitSeed? = null
    }
    private val periods = object : PeriodNavigator {
        override suspend fun prepareCurrent() = "nov"

        override suspend fun previousPeriodId(fromId: String) = null

        override suspend fun nextPeriodId(fromId: String) = null
    }
    private val categories = object : CategoryReader {
        override fun observe(kind: CategoryKind): Flow<List<CategoryWithStats>> = flowOf(
            listOf(
                CategoryWithStats(
                    Category("food", "Food", null, "i", "c", CategoryKind.EXPENSE, null, 3, false, false, false, templateKey = "food"),
                    CategoryStats(0, Money.ZERO, null),
                ),
            ),
        )

        override suspend fun get(id: String) = null

        override suspend fun transactionCount(id: String) = 0
    }
    private var revision = 0L
    private var builds = 0
    private val cache = ProfileCache { revision }

    private fun loader() = BehaviourLoader(ledger, board, periods, categories, { BehaviourRules() }, cache, clock)

    private suspend fun ask(frame: QuestionFrame) = (DiagnoseSpendingAction(loader()).run(frame, ActionContext.MANUAL) as PennyResult.Ok).value

    @Test fun theProfileIsCachedUntilAWrite() = runTest {
        spend("2026-11-03", 200)
        suspend fun profile() = cache.get(nov, d("2026-11-27"), BehaviourRules()) {
            builds++
            null
        }
        profile()
        profile()
        assertEquals(1, builds)
        revision++
        profile()
        assertEquals(2, builds, "DS-19: an edit after an answer makes the profile stale")
        cache.get(nov, d("2026-11-28"), BehaviourRules()) {
            builds++
            null
        }
        assertEquals(3, builds, "a new day rebuilds it")
    }

    @Test fun anOldDayIsReadEvenOutsideTheSliceAndTheOtherYearIsSaid() = runTest {
        spend("2025-12-27", 300)
        spend("2024-12-27", 500)
        val a = ask(QuestionFrame(asks = setOf(SpendAsk.TOTAL), period = FramePeriod.Dates(d("2025-12-27"), d("2025-12-27"))))
        assertEquals(Money.rupees(300), a.total)
        assertEquals(d("2024-12-27"), a.frame.otherYear)
        assertEquals(FindingType.YEAR_CHOICE, a.findings.last().type)
    }

    /** DS-25: a long ledger isn't read whole: the slice is three periods and the current one. */
    @Test fun ds25TheSliceCoversThreePeriodsBeforeTheBudgetPeriod() = runTest {
        spend("2026-10-10", 100)
        spend("2026-11-03", 200)
        val a = ask(QuestionFrame(asks = setOf(SpendAsk.TOTAL)))
        assertEquals(Money.rupees(200), a.total)
        assertEquals(d("2026-10-01") to d("2026-11-27"), reads.first())
    }

    @Test fun overrunStatusWithoutLimitsSaysSo() = runTest {
        spend("2026-11-03", 200)
        val a = OverrunStatusAction(loader()).run(OverrunQuery(), ActionContext.MANUAL)
        assertIs<PennyResult.Ok<*>>(a)
        assertEquals(FindingType.NO_BUDGETS, (a.value as app.pennypulse.domain.behaviour.Analysis).findings.single().type)
    }
}
