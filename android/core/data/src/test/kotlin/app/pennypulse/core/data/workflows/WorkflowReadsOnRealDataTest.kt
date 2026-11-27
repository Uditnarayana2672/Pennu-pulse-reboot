package app.pennypulse.core.data.workflows

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.analysis.AccountSpend
import app.pennypulse.core.actions.analysis.CategoryTrend
import app.pennypulse.core.actions.analysis.CategoryTrendAction
import app.pennypulse.core.actions.analysis.DaySpending
import app.pennypulse.core.actions.analysis.SpendingByAccountAction
import app.pennypulse.core.actions.analysis.SpendingByDayAction
import app.pennypulse.core.actions.analysis.TrendQuery
import app.pennypulse.core.actions.budget.DaysLeftInPeriodAction
import app.pennypulse.core.actions.budget.DaysLeftReport
import app.pennypulse.core.actions.budget.SafeToSpendAction
import app.pennypulse.core.actions.budget.SafeToSpendQuery
import app.pennypulse.core.actions.budget.SafeToSpendReport
import app.pennypulse.core.actions.budget.SpendBand
import app.pennypulse.core.actions.records.BiggestEntriesAction
import app.pennypulse.core.actions.records.BiggestQuery
import app.pennypulse.core.actions.records.GetEntryAction
import app.pennypulse.core.actions.records.LastEntriesAction
import app.pennypulse.core.actions.records.LedgerDate
import app.pennypulse.core.actions.records.LedgerDirection
import app.pennypulse.core.actions.records.LedgerQuery
import app.pennypulse.core.actions.records.LedgerReport
import app.pennypulse.core.actions.records.LoggingGaps
import app.pennypulse.core.actions.records.LoggingGapsAction
import app.pennypulse.core.actions.records.QueryLedgerAction
import app.pennypulse.core.actions.records.TransactionHit
import app.pennypulse.core.actions.records.UnusualEntriesAction
import app.pennypulse.core.actions.review.LearnedItem
import app.pennypulse.core.actions.review.ListLearnedAction
import app.pennypulse.core.actions.review.ListOpenProposalsAction
import app.pennypulse.core.actions.review.NoSpendDays
import app.pennypulse.core.actions.review.NoSpendDaysAction
import app.pennypulse.core.actions.review.OpenProposals
import app.pennypulse.core.actions.review.StreakStatus
import app.pennypulse.core.actions.review.StreakStatusAction
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.analysis.AnalysisRepository
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.HomeRepository
import app.pennypulse.core.data.budget.LedgerRepository
import app.pennypulse.core.data.budget.RecordsRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.review.RoomLearnedPreferences
import app.pennypulse.core.data.review.RoomProposalStore
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.data.rules.PostLogHistoryRepository
import app.pennypulse.core.data.rules.RuleStatsRepository
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.HabitLogEntity
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ReviewReason
import app.pennypulse.domain.rules.MistakeCheckLimits
import app.pennypulse.rules.StatsUpdater
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * P13 part F1 (review fix): the 13 read actions of the starting workflows, built from the REAL repositories over an in-memory Room
 * database and run through [ActionExecutor] on the AGENT channel, as the workflow runner does. The unit tests in `:core:actions` use
 * fake ports, so only this proves each action is wired to the right reader and reads what the screens show.
 *
 * One month is seeded (today is 2026-08-11, the period runs 28 Jul to 27 Aug). Expenses, in the order they are saved:
 * food ₹300 and ₹200 on 2 Aug from Wallet; transport ₹150 on 4 Aug from Card; food ₹100 on each of 5 to 10 Aug from Card;
 * food ₹5,000 on 10 Aug from Card. So food is ₹6,100, transport ₹150, in all ₹6,250.
 */
@RunWith(RobolectricTestRunner::class)
class WorkflowReadsOnRealDataTest {
    private lateinit var db: PennyDatabase
    private val today = LocalDate.parse("2026-08-11")
    private val clock = clockOn("2026-08-11")

    /** Each call is a second later, so "newest saved first" has an order to follow. The day never changes. */
    private val ticking =
        object : Clock() {
            private var at = clock.instant()

            override fun getZone(): ZoneId = clock.zone

            override fun withZone(zone: ZoneId): Clock = this

            override fun instant(): Instant = at.also { at = at.plusSeconds(1) }
        }
    private lateinit var executor: ActionExecutor
    private lateinit var home: HomeRepository
    private lateinit var budget: BudgetRepository
    private lateinit var proposals: RoomProposalStore
    private lateinit var learned: RoomLearnedPreferences
    private lateinit var wallet: String
    private lateinit var card: String
    private lateinit var foodId: String
    private lateinit var otherId: String
    private lateinit var otherName: String
    private lateinit var periodId: String

    @Before fun open() {
        db = newDb()
        onboard(db)
        val ids = SeqIds("x")
        val categories = RoomCategoryRepository(db, clock, ids)
        val accounts = AccountRepository(db, clock, ids)
        val records = RecordsRepository(db, clock)
        val ledger = LedgerRepository(db, java.time.ZoneId.of("Asia/Kolkata"))
        val analysis = AnalysisRepository(db, clock)
        home = HomeRepository(db, clock)
        budget = BudgetRepository(db, clock, ids)
        proposals = RoomProposalStore(db, clock)
        learned = RoomLearnedPreferences(db, clock, ids)
        val history = PostLogHistoryRepository(db, clock)
        val limits = { MistakeCheckLimits() }
        // The same constructions as the app's ActionsModule.
        val actions = setOf(
            SafeToSpendAction(home),
            DaysLeftInPeriodAction(budget, budget, clock),
            SpendingByAccountAction(analysis),
            SpendingByDayAction(analysis, clock),
            CategoryTrendAction(budget, analysis),
            BiggestEntriesAction(budget, records),
            UnusualEntriesAction(budget, records, RuleStatsRepository(db), limits),
            LoggingGapsAction(budget, records, clock),
            LastEntriesAction(budget, records),
            NoSpendDaysAction(budget, records, history, clock),
            StreakStatusAction(home),
            ListOpenProposalsAction(proposals),
            ListLearnedAction(learned, categories, accounts),
            QueryLedgerAction(ledger),
            GetEntryAction(ledger),
        )
        executor = ActionExecutor(SetActionCatalog(actions), PolicyEngine { app.pennypulse.domain.gate.GateDecision.Allowed }) { _, _, _ ->
            error("reads never go to review")
        }
        runUnit {
            wallet = accounts.save(null, "Wallet", "tabler:wallet", "cash", 0)
            card = accounts.save(null, "Card", "tabler:credit-card", "bank", 0)
            val live = db.categoryDao().allLive().filter { it.kind == "expense" }
            foodId = live.first { it.templateKey == "food" }.id
            otherId = live.first { it.templateKey != "food" }.id
            periodId = db.budgetPeriodDao().covering("2026-08-11")!!.id
            val txns = TransactionRepository(db, ticking, ids)

            suspend fun spend(
                id: String,
                category: String,
                rupees: Long,
                date: String,
                account: String,
            ) = txns.save(
                TransactionDraft(id, AddMode.EXPENSE, Money.rupees(rupees), categoryId = category, accountId = account, date = LocalDate.parse(date)),
            )
            spend("t1", foodId, 300, "2026-08-02", wallet)
            spend("t2", foodId, 200, "2026-08-02", wallet)
            spend("t3", otherId, 150, "2026-08-04", card)
            (5..10).forEach { d -> spend("s$d", foodId, 100, "2026-08-%02d".format(d), card) }
            spend("t10", foodId, 5_000, "2026-08-10", card)
            // In the app the StatsUpdater rebuilds the mistake check's history at start and on every save; do the same here.
            StatsUpdater(RuleStatsRepository(db), DomainEventBus(), clock).rebuild()
            otherName = db.categoryDao().get(otherId)!!.name
        }
    }

    @After fun close() = db.close()

    private suspend fun run(
        name: ActionName,
        input: Any?,
    ): Any? {
        val r = executor.execute(name, input, ActionContext(Channel.AGENT, locked = false))
        return assertIs<PennyResult.Ok<*>>(r, "$name: $r").value
    }

    @Test fun ledgerDeduplicatesTransfersAndExcludesMarkedAndDeletedRows() = runUnit {
        val writer = TransactionRepository(db, ticking, SeqIds("ledger"))
        val transfer = TransactionDraft("ledger-transfer", AddMode.TRANSFER, Money(100), fromAccountId = wallet, toAccountId = card)
        writer.save(transfer)
        RoomReviewMarks(db, clock).mark("t1", ReviewReason.CATEGORY_GUESSED)
        assertIs<PennyResult.Ok<*>>(writer.deleteTransaction("t2"))
        val query = LedgerQuery(today, LedgerDate.Period(periodId))
        val report = run(QueryLedgerAction.NAME, query) as LedgerReport
        assertEquals(8, report.count)
        assertEquals(1, report.excludedTransfers)
        assertEquals(1, report.excludedReview)
        assertEquals(Money.rupees(5_750), report.total.amount)
        val transferOnly = run(QueryLedgerAction.NAME, query.copy(direction = LedgerDirection.TRANSFER, accounts = setOf(card))) as LedgerReport
        val row = transferOnly.rows.single().entry!!
        assertEquals("from", row.txn.transferRole)
        assertEquals(card, row.peerAccountId)
        val reviewed = run(GetEntryAction.NAME, "t1") as LedgerEntry
        assertTrue(reviewed.needsReview)
        assertIs<PennyResult.Err>(executor.execute(GetEntryAction.NAME, "t2", ActionContext(Channel.AGENT, locked = false)))
    }

    @Test fun spendingByAccountIsEachAccountsTotalBiggestFirst() = runUnit {
        assertEquals(
            listOf(AccountSpend("Card", Money.rupees(5_750)), AccountSpend("Wallet", Money.rupees(500))),
            run(SpendingByAccountAction.NAME, periodId),
        )
    }

    @Test fun spendingByDayAveragesOverEveryDayPassedAndSplitsTheWeekend() = runUnit {
        val d = run(SpendingByDayAction.NAME, periodId) as DaySpending
        // 28 Jul to 11 Aug: 15 days, of which Sat 1, Sun 2, Sat 8, Sun 9 Aug are the weekend.
        assertEquals(15, d.daysPassed)
        assertEquals(Money.rupees(6_250), d.spent)
        assertEquals(Money(41_666), d.averagePerDay) // 625,000 paise over 15 days, rounded down
        assertEquals(Money(17_500), d.weekendAverage) // (500 + 100 + 100) over 4 days
        assertEquals(Money(50_454), d.weekdayAverage) // 5,550 over 11 days, rounded down
        assertEquals(LocalDate.parse("2026-08-10"), d.busiestDay)
    }

    @Test fun biggestEntriesAreRankedAndLastEntriesFollowTheOrderTheyWereSaved() = runUnit {
        val big = run(BiggestEntriesAction.NAME, BiggestQuery(count = 3)) as List<*>
        assertEquals(
            listOf(Money.rupees(5_000) to "Food", Money.rupees(300) to "Food", Money.rupees(200) to "Food"),
            big.map { (it as TransactionHit).amount to it.category },
        )
        val onlyOther = run(BiggestEntriesAction.NAME, BiggestQuery(category = otherName.uppercase(), count = 5)) as List<*>
        assertEquals(listOf(Money.rupees(150)), onlyOther.map { (it as TransactionHit).amount }, "a category narrows it, by name, in any case")
        val last = run(LastEntriesAction.NAME, 2) as List<*>
        assertEquals(
            listOf("t10" to Money.rupees(5_000), "s10" to Money.rupees(100)),
            last.map { (it as TransactionHit).id to it.amount },
            "newest saved first",
        )
    }

    @Test fun unusualEntriesAreTheOnesTheMistakeCheckWouldCallExtreme() = runUnit {
        val unusual = run(UnusualEntriesAction.NAME, null) as List<*>
        assertEquals(listOf("t10"), unusual.map { (it as TransactionHit).id }, "₹5,000 against a ₹100 usual, nothing else stands out")
    }

    @Test fun loggingGapsAreTheDaysNothingWasLoggedBetweenTheFirstEntryAndYesterday() = runUnit {
        val g = run(LoggingGapsAction.NAME, null) as LoggingGaps
        assertEquals(listOf(LocalDate.parse("2026-08-03")), g.gaps)
        assertEquals(LocalDate.parse("2026-08-02"), g.checkedFrom)
        assertEquals(LocalDate.parse("2026-08-10"), g.checkedTo, "today is not over, so it is never a gap")
        assertEquals(8, g.loggedDays)
    }

    @Test fun noSpendDaysCountOnlyConfirmedDaysOfThisPeriodUpToToday() = runUnit {
        fun day(
            date: String,
            confirmed: Boolean,
        ) = HabitLogEntity(
            "h-$date",
            LocalUser.ID,
            date,
            zeroSpendConfirmed = confirmed,
            logged = confirmed,
            createdAt = "2026-08-11T06:00:00Z",
            updatedAt = "2026-08-11T06:00:00Z",
        )
        listOf(day("2026-07-20", true), day("2026-08-03", true), day("2026-08-07", false), day("2026-08-12", true)).forEach { db.habitLogDao().insert(it) }
        val n = run(NoSpendDaysAction.NAME, null) as NoSpendDays
        assertEquals(1, n.count, "20 Jul is before the period, 7 Aug was not confirmed, 12 Aug has not happened")
        assertEquals(today, n.to)
    }

    @Test fun streakStatusIsWhatHomeShows() = runUnit {
        val s = run(StreakStatusAction.NAME, Unit) as StreakStatus
        val shown = home.observe().first().model?.streak
        assertEquals(
            StreakStatus(shown?.current ?: 0, shown?.longest ?: 0, shown?.freezesLeft ?: 0, shown?.loggedToday ?: home.observe().first().loggedToday),
            s,
        )
    }

    @Test fun safeToSpendIsWhatHomeShowsAndTheBandFollowsTheAmount() = runUnit {
        val safe = home.observe().first().model?.safe
        val r = executor.execute(SafeToSpendAction.NAME, SafeToSpendQuery(Money.rupees(1)), ActionContext(Channel.AGENT, locked = false))
        // The onboarding seed sets limits, so Home has a figure; if that ever changes this test must say so, not pass by doing nothing.
        assertTrue(safe != null, "the seeded month has a safe-to-spend figure")
        val report = assertIs<PennyResult.Ok<*>>(r).value as SafeToSpendReport
        assertEquals(safe!!.displayed, report.today)
        assertEquals(safe.leftToday, report.leftToday)
        assertEquals(safe.spentToday, report.spentToday)
        assertEquals(safe.ahead, report.ahead)
        assertEquals(if (Money.rupees(1).minor <= safe.leftToday.minor) SpendBand.WITHIN_TODAY else SpendBand.OVER_TODAY, report.band)
        val huge = run(SafeToSpendAction.NAME, SafeToSpendQuery(Money.rupees(9_999_999))) as SafeToSpendReport
        assertEquals(SpendBand.OVER_TODAY, huge.band)
    }

    @Test fun daysLeftCountsTodayInBothAndSumsWhatTheLimitsStillAllow() = runUnit {
        val r = run(DaysLeftInPeriodAction.NAME, null) as DaysLeftReport
        val start = LocalDate.parse(db.budgetPeriodDao().covering("2026-08-11")!!.startsOn)
        val end = LocalDate.parse(db.budgetPeriodDao().covering("2026-08-11")!!.endsOn)
        assertEquals(ChronoUnit.DAYS.between(start, end).toInt() + 1, r.total)
        assertEquals(ChronoUnit.DAYS.between(start, today).toInt() + 1, r.elapsed, "today is counted")
        assertEquals(r.total - r.elapsed + 1, r.left, "and today is counted in what is left too")
        val rows = budget.observeBoard(periodId).first()!!.model.rows
        assertEquals(Money(rows.sumOf { maxOf(0L, it.figures.remaining.minor) }), r.budgetLeft, "what the Budget screen says is left")
        assertEquals(if (r.left > 0) r.budgetLeft.minor / r.left else 0L, r.perDayLeft.minor)
    }

    @Test fun categoryTrendSeparatesTheMonthInProgressFromCompleteMonths() = runUnit {
        val t = run(CategoryTrendAction.NAME, TrendQuery("Food", 6)) as CategoryTrend
        assertEquals(Money.rupees(6_100), t.thisSoFar, "food so far this period")
        assertEquals(Money.rupees(6_100), t.points.last().second, "the last point is this period")
        // Whatever earlier periods exist, the unfinished one is never one of the months the trend is read from.
        assertTrue(t.points.size == 1 || t.lastComplete != null)
    }

    @Test fun listOpenProposalsCountsFormsRowsAndReadyRows() = runUnit {
        val ready = Proposal.Log("p1", AddMode.EXPENSE, Money.rupees(90), foodId, null, today, null)
        val empty = Proposal.Log("p2", AddMode.EXPENSE, null, null, null, today, null)
        proposals.insert(ProposalBatch("b1", ProposalOrigin.NL_TEXT, BatchStatus.OPEN, null, Instant.parse("2026-08-11T06:30:00Z"), listOf(ready, empty)))
        assertEquals(OpenProposals(batches = 1, rows = 2, ready = 1), run(ListOpenProposalsAction.NAME, Unit))
    }

    @Test fun listLearnedNamesWhatEachWordMeansMostConfirmedFirst() = runUnit {
        learned.record(PreferenceKind.WORD_TO_ACCOUNT, "hdfc", card)
        learned.record(PreferenceKind.WORD_TO_CATEGORY, "rapido", foodId)
        learned.record(PreferenceKind.WORD_TO_CATEGORY, "rapido", foodId)
        val items = run(ListLearnedAction.NAME, Unit) as List<*>
        assertEquals(
            listOf(
                LearnedItem("rapido", PreferenceKind.WORD_TO_CATEGORY, "Food", 2),
                LearnedItem("hdfc", PreferenceKind.WORD_TO_ACCOUNT, "Card", 1),
            ),
            items,
        )
    }
}
