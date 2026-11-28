package app.pennypulse.core.data.choices

import app.pennypulse.core.actions.behaviour.NetAnalysisReader
import app.pennypulse.core.actions.behaviour.NetLedgerReader
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.analysis.AnalysisRepository
import app.pennypulse.core.data.budget.LedgerRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.review.ProposalJson
import app.pennypulse.domain.behaviour.LinkKind
import app.pennypulse.domain.behaviour.LinkRequest
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ChoiceProposal
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P17 part H on a real database: `txn_link`, and the two readers only chat gets. */
@RunWith(RobolectricTestRunner::class)
class LinkRepositoryTest {
    private val db = newDb()
    private val clock = clockOn("2026-08-11")
    private val txns = TransactionRepository(db, clock, SeqIds("t"))
    private val links = RoomTxnLinkStore(db, clock, SeqIds("l"))

    @Before fun open() = runBlocking {
        onboard(db)
        val food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
        val refund = db.categoryDao().allLive().first { it.templateKey == "refund" }.id
        val other = db.categoryDao().allLive().first { it.templateKey == "other_income" }.id
        save(TransactionDraft("dinner", AddMode.EXPENSE, Money.rupees(4_000), categoryId = food))
        save(TransactionDraft("friend", AddMode.INCOME, Money.rupees(2_500), categoryId = other))
        save(TransactionDraft("shop", AddMode.INCOME, Money.rupees(300), categoryId = refund))
    }

    @After fun close() = db.close()

    private suspend fun save(draft: TransactionDraft) {
        assertIs<PennyResult.Ok<*>>(txns.saveTransaction(draft))
    }

    private suspend fun confirm(from: String, rupees: Long) = links.confirm(LinkRequest(from, "dinner", Money.rupees(rupees)))

    @Test fun theKindFollowsFromTheMoneyAndNeitherSideCanBeOverclaimed() = runBlocking {
        assertIs<PennyResult.Err>(confirm("friend", 2_600))
        assertIs<PennyResult.Err>(links.confirm(LinkRequest("dinner", "friend", Money.rupees(1))), "money in settles a payment, never the reverse")
        assertIs<PennyResult.Ok<Unit>>(confirm("friend", 2_500))
        assertIs<PennyResult.Ok<Unit>>(confirm("shop", 300))
        assertEquals(listOf(LinkKind.REPAYMENT, LinkKind.REFUND), links.load().sortedByDescending { it.amount }.map { it.kind })
    }

    @Test fun aDeletedEntryTakesItsLinkOutOfTheNumbersAndRemovingCanBeRedone() = runBlocking {
        confirm("friend", 2_500)
        links.remove("friend", "dinner")
        assertTrue(links.load().isEmpty())
        confirm("friend", 2_000)
        assertEquals(Money.rupees(2_000), links.load().single().amount)
        txns.deleteTransaction("friend")
        assertTrue(links.load().isEmpty())
    }

    @Test fun chatsReadersUsePersonalCostWhileThePagesKeepWhatWasRecorded() = runBlocking {
        confirm("friend", 2_500)
        val day = LocalDate.now(clock)
        val recorded = AnalysisRepository(db, clock)
        val period = db.budgetPeriodDao().all().single().id
        val page = checkNotNull(recorded.observe(period).first()).snapshot
        val chat = checkNotNull(NetAnalysisReader(recorded, links).observe(period).first()).snapshot
        assertEquals(Money.rupees(4_000), page.expense)
        assertEquals(Money.rupees(2_800), page.income)
        assertEquals(Money.rupees(1_500), chat.expense)
        assertEquals(Money.rupees(300), chat.income)
        assertEquals(Money.rupees(1_500), chat.expenseRollup.shares.single().amount)
        assertEquals(page.total, chat.total, "what was saved doesn't change")
        val rows = NetLedgerReader(LedgerRepository(db, clock.zone), links).entries(day, day).associate { it.txn.id to it.txn.amount }
        assertEquals(mapOf("dinner" to Money.rupees(1_500), "shop" to Money.rupees(300)), rows)
    }

    @Test fun aLinkRowComesBackFromTheReviewList() {
        val row = ChoiceProposal.Link("1", LinkRequest("friend", "dinner", Money.rupees(2_500)), "It came back")
        assertEquals(row, ProposalJson.decode(row.id, row.actionName, ProposalJson.encode(row)))
    }
}
