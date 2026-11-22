package app.pennypulse.core.actions

import app.pennypulse.core.actions.analysis.CategoryTrendAction
import app.pennypulse.core.actions.analysis.SpendingByAccountAction
import app.pennypulse.core.actions.analysis.SpendingByDayAction
import app.pennypulse.core.actions.analysis.Trend
import app.pennypulse.core.actions.analysis.TrendQuery
import app.pennypulse.core.actions.budget.SafeToSpendAction
import app.pennypulse.core.actions.budget.SafeToSpendQuery
import app.pennypulse.core.actions.budget.SpendBand
import app.pennypulse.core.actions.records.BiggestEntriesAction
import app.pennypulse.core.actions.records.BiggestQuery
import app.pennypulse.core.actions.records.LastEntriesAction
import app.pennypulse.core.actions.records.LoggingGapsAction
import app.pennypulse.core.actions.records.UnusualEntriesAction
import app.pennypulse.core.actions.review.ListOpenProposalsAction
import app.pennypulse.core.actions.review.NoSpendDaysAction
import app.pennypulse.core.actions.review.StreakStatusAction
import app.pennypulse.domain.analysis.AccountRow
import app.pennypulse.domain.analysis.AnalysisMath
import app.pennypulse.domain.analysis.AnalysisSnapshot
import app.pennypulse.domain.analysis.AnalysisView
import app.pennypulse.domain.analysis.CategoryTotal
import app.pennypulse.domain.analysis.DayValue
import app.pennypulse.domain.analysis.Label
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.HomeModel
import app.pennypulse.domain.budget.HomeState
import app.pennypulse.domain.budget.HomeView
import app.pennypulse.domain.budget.PaceCalculator
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.budget.RecordsBoard
import app.pennypulse.domain.budget.RecordsView
import app.pennypulse.domain.budget.ReminderInfo
import app.pennypulse.domain.budget.SafeToSpendResult
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.AnalysisReader
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.rules.AmountStat
import app.pennypulse.domain.rules.CategoryFact
import app.pennypulse.domain.rules.EntryFact
import app.pennypulse.domain.rules.KeywordAmountStat
import app.pennypulse.domain.rules.KeywordCategoryStat
import app.pennypulse.domain.rules.MistakeCheckLimits
import app.pennypulse.domain.rules.PeriodFact
import app.pennypulse.domain.rules.PostLogHistory
import app.pennypulse.domain.rules.RuleStatsReader
import app.pennypulse.domain.streak.StreakSnapshot
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** The P13 part F reads on invented data (test-only figures). Today is Thursday 2026-07-16; the period is July. */
class WorkflowReadsTest {
    private val today = LocalDate.parse("2026-07-16")
    private val clock: Clock = Clock.fixed(today.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
    private val july = PeriodSpan("jul", LocalDate.parse("2026-07-01"), LocalDate.parse("2026-07-31"))
    private val ctx = ActionContext.MANUAL
    private val periods =
        object : PeriodNavigator {
            val order = listOf("apr", "may", "jun", "jul")

            override suspend fun prepareCurrent() = "jul"

            override suspend fun previousPeriodId(fromId: String) = order.getOrNull(order.indexOf(fromId) - 1)

            override suspend fun nextPeriodId(fromId: String) = order.getOrNull(order.indexOf(fromId) + 1)
        }

    // ------------------------------------------------------------------ analysis
    private fun snapshot(
        span: PeriodSpan,
        food: Long,
        daily: List<DayValue> = emptyList(),
        accounts: List<AccountRow> = emptyList(),
    ): AnalysisView {
        val label = { key: String? -> Label(if (key == "food") "Food" else "Other", null) }
        val expenses = listOf(CategoryTotal("food", Money(food)))
        val s =
            AnalysisSnapshot(
                span,
                Money(food),
                Money.ZERO,
                accounts,
                AnalysisMath.rollup(expenses, label),
                AnalysisMath.rollup(emptyList(), label),
                daily,
                emptyList(),
            )
        return AnalysisView(span, hasPrevious = false, hasNext = false, snapshot = s)
    }

    private fun month(
        id: String,
        m: Int,
    ) = PeriodSpan(id, LocalDate.of(2026, m, 1), LocalDate.of(2026, m, 1).plusMonths(1).minusDays(1))

    private val analysis =
        object : AnalysisReader {
            val views =
                mapOf(
                    "apr" to snapshot(month("apr", 4), 400_000),
                    "may" to snapshot(month("may", 5), 500_000),
                    "jun" to snapshot(month("jun", 6), 600_000),
                    "jul" to
                        snapshot(
                            july,
                            900_000,
                            // Sat 11th 300, Sun 12th 100, Mon 13th 200; nothing else up to today.
                            listOf(
                                DayValue(LocalDate.parse("2026-07-11"), Money(30_000)),
                                DayValue(LocalDate.parse("2026-07-12"), Money(10_000)),
                                DayValue(LocalDate.parse("2026-07-13"), Money(20_000)),
                                DayValue(LocalDate.parse("2026-07-20"), Money(99_900)),
                            ),
                            listOf(
                                AccountRow("a1", "Wallet", null, Money(20_000), Money.ZERO),
                                AccountRow("a2", "Card", null, Money(50_000), Money.ZERO),
                                AccountRow("a3", "Savings", null, Money.ZERO, Money(1_000)),
                            ),
                        ),
                )

            override fun observe(periodId: String): Flow<AnalysisView?> = flowOf(views[periodId])
        }

    @Test fun spendingByDayAveragesOverEveryDayPassedAndSplitsTheWeekend() = runTest {
        val r = assertIs<PennyResult.Ok<*>>(SpendingByDayAction(analysis, clock).run("jul", ctx)).value as app.pennypulse.core.actions.analysis.DaySpending
        assertEquals(16, r.daysPassed, "the 1st to today, a future day is never counted")
        assertEquals(60_000L, r.spent.minor)
        assertEquals(3_750L, r.averagePerDay.minor) // 600.00 / 16 days
        // Weekend days passed: 4, 5, 11, 12 -> 400 / 4 = 100. Weekdays: 12 -> 200 / 12 = 16.66 -> 16.66 rounded down.
        assertEquals(10_000L, r.weekendAverage.minor)
        assertEquals(1_666L, r.weekdayAverage.minor)
        assertEquals(LocalDate.parse("2026-07-11"), r.busiestDay)
    }

    @Test fun categoryTrendListsOldestFirstAndComparesCompleteMonthsOnly() = runTest {
        val r = assertIs<PennyResult.Ok<*>>(
            CategoryTrendAction(periods, analysis).run(TrendQuery("Food", 3), ctx),
        ).value as app.pennypulse.core.actions.analysis.CategoryTrend
        assertEquals(listOf(500_000L, 600_000L, 900_000L), r.points.map { it.second.minor }, "May, June and July so far")
        assertEquals(900_000L, r.thisSoFar?.minor, "the month in progress is reported as so far")
        assertEquals(600_000L, r.lastComplete?.minor)
        assertEquals(500_000L, r.previousAverage.minor, "the average is of the complete months before June, not of the unfinished one")
        assertEquals(Trend.UP, r.trend) // June 600 against May 500: more than a tenth up
        val one = assertIs<PennyResult.Ok<*>>(
            CategoryTrendAction(periods, analysis).run(TrendQuery("food", 12), ctx),
        ).value as app.pennypulse.core.actions.analysis.CategoryTrend
        assertEquals(4, one.points.size, "only periods that exist")
    }

    /** Review fix: early in a month, the few days so far looked like a big drop against whole months, so every category read "down". */
    @Test fun aMonthThatJustStartedIsNeverReadAsADropAgainstWholeMonths() = runTest {
        val steady =
            object : AnalysisReader {
                val views = mapOf(
                    "apr" to snapshot(month("apr", 4), 500_000),
                    "may" to snapshot(month("may", 5), 500_000),
                    "jun" to snapshot(month("jun", 6), 500_000),
                    "jul" to snapshot(july, 30_000), // three days in: ₹300 so far
                )

                override fun observe(periodId: String): Flow<AnalysisView?> = flowOf(views[periodId])
            }
        val r = assertIs<PennyResult.Ok<*>>(
            CategoryTrendAction(periods, steady).run(TrendQuery("Food", 4), ctx),
        ).value as app.pennypulse.core.actions.analysis.CategoryTrend
        assertEquals(Trend.SAME, r.trend, "steady spending is steady, whatever day of the month it is")
        assertEquals(30_000L, r.thisSoFar?.minor)
        assertEquals(500_000L, r.lastComplete?.minor)
        // With one complete month there is nothing to compare it with: no trend at all, never a guess.
        val two = assertIs<PennyResult.Ok<*>>(
            CategoryTrendAction(periods, steady).run(TrendQuery("Food", 2), ctx),
        ).value as app.pennypulse.core.actions.analysis.CategoryTrend
        assertEquals(null, two.trend)
        assertEquals(500_000L, two.lastComplete?.minor)
    }

    @Test fun spendingByAccountLeavesOutAccountsWithNoSpendingBiggestFirst() = runTest {
        val r = assertIs<PennyResult.Ok<*>>(SpendingByAccountAction(analysis).run("jul", ctx)).value as List<*>
        assertEquals(listOf("Card", "Wallet"), r.map { (it as app.pennypulse.core.actions.analysis.AccountSpend).name })
    }

    // ------------------------------------------------------------------ records
    private fun txn(
        id: String,
        day: Int,
        amount: Long,
        category: String? = "food",
        direction: String = "out",
        createdMinute: Long = day.toLong(),
    ) = RecordTxn(
        id, direction, null,
        Money(
            amount,
        ),
        LocalDate.of(2026, 7, day), Instant.EPOCH, LocalDate.of(2026, 7, day), Instant.ofEpochSecond(createdMinute * 60), "manual", false, category,
        if (category == "food") "Food" else "Travel", null, null, null, "acc", "Wallet", null, 1,
    )

    private val rows =
        listOf(
            txn("t1", 2, 20_000),
            txn("t2", 3, 500_000),
            txn("t3", 3, 25_000, "travel"),
            txn("t4", 7, 30_000),
            txn("t5", 9, 200_000, direction = "in", category = null),
        )
    private val records =
        object : RecordsReader {
            override fun observe(periodId: String): Flow<RecordsView?> =
                flowOf(if (periodId == "jul") RecordsView("jul", july, false, false, RecordsBoard.build(july, today, rows)) else null)
        }

    @Test fun biggestEntriesAreExpensesBiggestFirstOptionallyOfOneCategory() = runTest {
        val all = assertIs<PennyResult.Ok<*>>(BiggestEntriesAction(periods, records).run(BiggestQuery(count = 2), ctx)).value as List<*>
        assertEquals(listOf("t2", "t4"), all.map { (it as app.pennypulse.core.actions.records.TransactionHit).id })
        val travel = assertIs<PennyResult.Ok<*>>(BiggestEntriesAction(periods, records).run(BiggestQuery(category = "Travel"), ctx)).value as List<*>
        assertEquals(listOf("t3"), travel.map { (it as app.pennypulse.core.actions.records.TransactionHit).id })
    }

    private val stats =
        object : RuleStatsReader {
            override suspend fun keywordCategories(keywords: Collection<String>): List<KeywordCategoryStat> = emptyList()

            override suspend fun keywordAmounts(keywords: Collection<String>): List<KeywordAmountStat> = emptyList()

            override suspend fun categoryAmount(categoryId: String): AmountStat? =
                when (categoryId) {
                    "food" -> AmountStat(medianMinor = 25_000, spreadMinor = 5_000, count = 8)
                    "travel" -> AmountStat(medianMinor = 1_000, spreadMinor = 100, count = 2) // too few entries yet
                    else -> null
                }

            override suspend fun suppressed(patternKeys: Collection<String>): Set<String> = emptySet()
        }

    @Test fun unusualEntriesUseTheMistakeChecksCategoryRuleAndNothingBeforeEnoughHistory() = runTest {
        val r = assertIs<PennyResult.Ok<*>>(UnusualEntriesAction(periods, records, stats) { MistakeCheckLimits() }.run(null, ctx)).value as List<*>
        // food median 250, spread 50: 5 000 is at least 5 times and 4 spreads above; 200 and 300 are not; travel has only 2 entries.
        assertEquals(listOf("t2"), r.map { (it as app.pennypulse.core.actions.records.TransactionHit).id })
    }

    @Test fun loggingGapsStartAtTheFirstLoggedDayAndStopYesterday() = runTest {
        val r = assertIs<PennyResult.Ok<*>>(LoggingGapsAction(periods, records, clock).run(null, ctx)).value as app.pennypulse.core.actions.records.LoggingGaps
        assertEquals(LocalDate.parse("2026-07-02"), r.checkedFrom)
        assertEquals(LocalDate.parse("2026-07-15"), r.checkedTo)
        assertEquals(listOf(4, 5, 6, 8, 10, 11, 12, 13, 14, 15), r.gaps.map { it.dayOfMonth })
    }

    @Test fun lastEntriesAreTheNewestSaved() = runTest {
        val r = assertIs<PennyResult.Ok<*>>(LastEntriesAction(periods, records).run(2, ctx)).value as List<*>
        assertEquals(listOf("t5", "t4"), r.map { (it as app.pennypulse.core.actions.records.TransactionHit).id })
    }

    @Test fun noSpendDaysAskTheConfirmedCountUpToToday() = runTest {
        var asked: Pair<LocalDate, LocalDate>? = null
        val history =
            object : PostLogHistory {
                override suspend fun category(categoryId: String): CategoryFact? = null

                override suspend fun entries(from: LocalDate, to: LocalDate): List<EntryFact> = emptyList()

                override suspend fun period(txnId: String): PeriodFact? = null

                override suspend fun streak() = 0

                override suspend fun noSpendDays(from: LocalDate, to: LocalDate): Int = 3.also { asked = from to to }
            }
        val r = assertIs<PennyResult.Ok<*>>(
            NoSpendDaysAction(periods, records, history, clock).run(null, ctx),
        ).value as app.pennypulse.core.actions.review.NoSpendDays
        assertEquals(3, r.count)
        assertEquals(july.startsOn to today, asked)
    }

    // ------------------------------------------------------------------ home and review
    private fun home(
        safe: SafeToSpendResult?,
        streak: StreakSnapshot? = null,
    ) = object : HomeReader {
        override fun observe(): Flow<HomeView> =
            flowOf(
                HomeView(
                    HomeModel(HomeState.Ready, july, PaceCalculator.clock(july, today), safe, null, emptyList(), null, streak),
                    hasProfile = true,
                    loggedToday = true,
                    reminder = ReminderInfo(null, null, 0, 0, false),
                ),
            )
    }

    private val safe =
        SafeToSpendResult(
            displayed = Money(80_000),
            uncapped = Money(80_000),
            cap = Money(100_000),
            capApplied = false,
            baseline = Money(80_000),
            flexibleTotal = Money(1_000_000),
            flexibleRemaining = Money(500_000),
            expectedRemaining = Money(480_000),
            ahead = Money(20_000),
            spentToday = Money(30_000),
            leftToday = Money(50_000),
        )

    @Test fun safeToSpendSaysWhetherAnAmountFitsWhatIsLeftToday() = runTest {
        val action = SafeToSpendAction(home(safe))
        val within = assertIs<PennyResult.Ok<*>>(action.run(SafeToSpendQuery(Money(50_000)), ctx)).value as app.pennypulse.core.actions.budget.SafeToSpendReport
        assertEquals(SpendBand.WITHIN_TODAY, within.band)
        assertEquals(80_000L, within.today.minor)
        val over = assertIs<PennyResult.Ok<*>>(action.run(SafeToSpendQuery(Money(50_001)), ctx)).value as app.pennypulse.core.actions.budget.SafeToSpendReport
        assertEquals(SpendBand.OVER_TODAY, over.band)
        assertNull((assertIs<PennyResult.Ok<*>>(action.run(SafeToSpendQuery(), ctx)).value as app.pennypulse.core.actions.budget.SafeToSpendReport).band)
        assertEquals(PennyResult.Err(PennyError.NotFound), SafeToSpendAction(home(null)).run(SafeToSpendQuery(), ctx), "no budget, no figure")
    }

    @Test fun streakStatusCountsTodayOnceLogged() = runTest {
        val s = StreakSnapshot(4, 9, 1, null, null, emptyList(), loggedToday = true, missedYesterday = false, evaluatedThrough = today)
        val r = assertIs<PennyResult.Ok<*>>(StreakStatusAction(home(safe, s)).run(Unit, ctx)).value as app.pennypulse.core.actions.review.StreakStatus
        assertEquals(5, r.current)
        assertEquals(9, r.longest)
    }

    @Test fun openProposalsCountFormsRowsAndReadyRows() = runTest {
        val rowReady = Proposal.Log("r1", AddMode.EXPENSE, Money(100), "food", null, today, null)
        val rowGrey = Proposal.Log("r2", AddMode.EXPENSE, null, "food", null, today, null)
        val store =
            object : ProposalStore {
                override fun observeOpen(): Flow<List<ProposalBatch>> = flowOf(
                    listOf(ProposalBatch("b", ProposalOrigin.NL_TEXT, BatchStatus.OPEN, null, Instant.EPOCH, listOf(rowReady, rowGrey))),
                )

                override fun observe(batchId: String): Flow<ProposalBatch?> = error("unused")

                override suspend fun get(batchId: String): ProposalBatch? = error("unused")

                override suspend fun insert(batch: ProposalBatch) = error("unused")

                override suspend fun replaceProposals(
                    batchId: String,
                    proposals: List<Proposal>,
                ) = error("unused")

                override suspend fun close(
                    batchId: String,
                    status: BatchStatus,
                ) = error("unused")

                override suspend fun delete(batchId: String) = error("unused")
            }
        val r = assertIs<PennyResult.Ok<*>>(ListOpenProposalsAction(store).run(Unit, ctx)).value as app.pennypulse.core.actions.review.OpenProposals
        assertEquals(app.pennypulse.core.actions.review.OpenProposals(1, 2, 1), r)
    }
}
