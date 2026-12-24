package app.pennypulse.feature.home

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.EditTransactionInput
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.actions.records.SaveReview
import app.pennypulse.core.actions.sms.LogBankSms
import app.pennypulse.core.actions.sms.SmsOutcome
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.review.RoomAtomicWrites
import app.pennypulse.core.data.review.RoomReviewFacts
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.data.sms.RoomSmsLedger
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.localmodel.NoteRead
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ReviewReason
import app.pennypulse.domain.sms.SmsMessage
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A bank message to Records and To review, over the real database. The messages are made up. */
@RunWith(RobolectricTestRunner::class)
class BankSmsLoggingTest {
    private lateinit var db: PennyDatabase
    private lateinit var sms: LogBankSms
    private lateinit var executor: ActionExecutor
    private lateinit var food: String
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.parse("2026-08-11")
    private val clock: Clock = Clock.fixed(today.atTime(LocalTime.of(18, 10)).atZone(zone).toInstant(), zone)
    private val ids = IdGenerator { UUID.randomUUID().toString() }
    private val marks by lazy { RoomReviewMarks(db, clock) }

    @Before fun open() = runBlocking {
        db = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        val onboarding = RoomOnboardingRepository(db, clock)
        onboarding.create(
            OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), onboarding.templates()),
        )
        food = db.categoryDao().allLive().first { it.templateKey == "food" }.id
        val accounts = AccountRepository(db, clock, ids)
        accounts.saveAccount(AccountDraft(null, "Wallet", "tabler:wallet", "cash", 0, primary = true))
        accounts.saveAccount(AccountDraft(null, "HDFC", "tabler:wallet", "bank", 0))
        val transactions = TransactionRepository(db, clock, ids)
        val categories = RoomCategoryRepository(db, clock, ids)
        val ledger = RoomSmsLedger(db)
        val review = SaveReview(RoomReviewFacts(db), marks, RoomAtomicWrites(db), clock, ledger)
        executor = ActionExecutor(
            SetActionCatalog(
                setOf(
                    LogTransactionAction(transactions, review),
                    EditTransactionAction(transactions),
                    DeleteTransactionAction(transactions),
                    CreateCategoryAction(categories),
                ),
            ),
            PolicyEngine { GateDecision.Allowed },
            NoReviewSink,
        )
        sms = LogBankSms(executor, ledger, accounts, categories, { _, _ -> PennyResult.Ok(NoteRead(emptyList(), emptyList())) }, clock)
    }

    @After fun close() = db.close()

    private fun payment(reference: Int, amount: Int = 115) = SmsMessage(
        "VM-HDFCBK-S",
        "Tnx Rs $amount on HDFC Bank Card 1111 at shop@examplebank by UPI 40000000000$reference",
        clock.instant(),
    )

    private suspend fun entries(): List<TxnEntity> {
        val ids = db.query("SELECT id FROM txn WHERE deleted_at IS NULL", null).use { rows ->
            buildList { while (rows.moveToNext()) add(rows.getString(0)) }
        }
        return ids.mapNotNull { db.txnDao().get(it) }
    }

    private suspend fun entry(amount: Int = 115) = entries().single { it.amountMinor == amount * 100L && it.source == "inbox" }

    private suspend fun reason(id: String) = marks.observe().first()[id]

    @Test fun `a payment is logged once, under Other, on the account named, and waits under To review`() = runBlocking {
        assertEquals(SmsOutcome.LOGGED, sms.log(payment(1)))
        val saved = entry()
        assertEquals("Other", db.categoryDao().get(saved.categoryId!!)!!.name)
        assertEquals("HDFC", db.accountDao().get(saved.accountId!!)!!.name)
        assertEquals("shop@examplebank", saved.merchant)
        assertEquals(ReviewReason.SMS_AUTO_ASSIGNED, reason(saved.id))
        assertNull(db.habitLogDao().get(saved.userId, today.toString()), "a bank message is not a day the person logged")
        assertEquals(SmsOutcome.SKIPPED, sms.log(payment(1)))
        executor.run<Unit>(DeleteTransactionAction.NAME, saved.id, ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog))
        assertEquals(SmsOutcome.SKIPPED, sms.log(payment(1)), "a removed entry stays removed")
    }

    @Test fun `the payee's category and words are filled next time, and quietly once they agreed twice`() = runBlocking {
        sms.log(payment(1))
        val first = entry()
        executor.run<Unit>(EditTransactionAction.NAME, EditTransactionInput(first.id, TxnEdit(Money(11500), food, today, "Zepto", first.accountId)))
        assertNull(reason(first.id))

        sms.log(payment(2, 120))
        val second = entry(120)
        assertEquals(food to "Zepto", second.categoryId to second.note)
        assertEquals(ReviewReason.SMS_AUTO_ASSIGNED, reason(second.id))
        marks.clear(second.id)

        sms.log(payment(3, 130))
        val third = entry(130)
        assertEquals(food, third.categoryId)
        assertNull(reason(third.id))
    }

    @Test fun `a payment already written down is flagged as a possible duplicate`() = runBlocking {
        executor.run<Any>(LogTransactionAction.NAME, TransactionDraft(ids.newId(), AddMode.EXPENSE, Money(11500), categoryId = food))
        sms.log(payment(1))
        assertEquals(ReviewReason.POSSIBLE_DUPLICATE, reason(entry().id))
    }

    @Test fun `what is not a payment logs nothing`() = runBlocking {
        val otp = SmsMessage("VM-HDFCBK-S", "123456 is your OTP for Rs 500 on HDFC Bank card", clock.instant())
        assertEquals(SmsOutcome.SKIPPED, sms.log(otp))
        assertTrue(entries().isEmpty())
    }
}
