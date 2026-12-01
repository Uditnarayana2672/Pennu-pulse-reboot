package app.pennypulse.feature.add

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.rules.RuleStatsRepository
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.MistakeCheckLimits
import app.pennypulse.rules.MistakeCheck
import app.pennypulse.rules.PostLogCard
import app.pennypulse.rules.PostLogResults
import app.pennypulse.rules.StatsUpdater
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.AfterClass
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AddViewModelTest {
    private lateinit var db: PennyDatabase
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock: Clock = Clock.fixed(LocalDate.parse("2026-08-11").atTime(LocalTime.of(18, 10)).atZone(zone).toInstant(), zone)
    private val ids = IdGenerator { UUID.randomUUID().toString() }

    @Before fun open() {
        db = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        runBlocking {
            val repo = RoomOnboardingRepository(db, clock)
            repo.create(OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), repo.templates()))
        }
    }

    @After fun close() {
        db.close()
    }

    companion object {
        // Set once per class: a ViewModel from the previous test can still read Main on another thread while the next test starts.
        @BeforeClass
        @JvmStatic
        fun mainOn() = Dispatchers.setMain(UnconfinedTestDispatcher())

        @AfterClass
        @JvmStatic
        fun mainOff() = Dispatchers.resetMain()
    }

    private val gateOn = MutableStateFlow(true)
    private val afterLog = MutableStateFlow(AfterLogPrefs())

    private fun model(handle: SavedStateHandle = SavedStateHandle()) = AddViewModel(
        TransactionRepository(db, clock, ids),
        RoomCategoryRepository(db, clock, ids),
        AccountRepository(db, clock, ids),
        TransactionRepository(db, clock, ids).let { txns ->
            ActionExecutor(
                SetActionCatalog(setOf(LogTransactionAction(txns), EditTransactionAction(txns))),
                PolicyEngine {
                    GateDecision.Allowed
                },
                NoReviewSink,
            )
        },
        clock,
        handle,
        MistakeCheck(RuleStatsRepository(db)) { MistakeCheckLimits() },
        FeatureGate { key -> if (key != FeatureKeys.MISTAKE_CHECK || gateOn.value) GateDecision.Allowed else GateDecision.Locked },
        object : AfterLogPreferences {
            override val prefs = afterLog

            override suspend fun set(prefs: AfterLogPrefs) {
                afterLog.value = prefs
            }
        },
        PostLogResults { id ->
            asked += id
            postLogCard
        },
    )

    /** What the post-log slot would answer, and which saves asked it (B4). */
    private var postLogCard: PostLogCard? = null
    private val asked = mutableListOf<String>()

    private suspend fun AddViewModel.await(what: (AddUiState) -> Boolean): AddUiState = withTimeout(10_000) { state.first(what) }

    private fun type(vm: AddViewModel, text: String) = text.forEach { vm.key(it.toString()) }

    private suspend fun categoryId(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id

    /**
     * P7 §0.2.6: Save is never disabled. With fields missing it marks all of them at once, shakes, writes nothing; each mark clears
     * as soon as its own field is filled, and the save then goes through.
     */
    @Test fun saveWithFieldsMissingMarksThemAndEachClearsOnFix() = runBlocking {
        val (hdfc, _) = accounts()
        val vm = model()
        vm.openAdd()
        vm.await { it.open && it.grid.isNotEmpty() && it.accounts.size == 2 }
        assertTrue(vm.state.value.errors.isEmpty()) // nothing is red before a save attempt
        vm.save()
        val all = vm.await { it.errors.isNotEmpty() }
        assertEquals(setOf(AddRules.Missing.AMOUNT, AddRules.Missing.CATEGORY, AddRules.Missing.ACCOUNT), all.errors)
        assertEquals(1, all.shake)
        type(vm, "260")
        assertEquals(setOf(AddRules.Missing.CATEGORY, AddRules.Missing.ACCOUNT), vm.await { AddRules.Missing.AMOUNT !in it.errors }.errors)
        vm.pickCategory(categoryId("groceries"))
        assertEquals(setOf(AddRules.Missing.ACCOUNT), vm.await { AddRules.Missing.CATEGORY !in it.errors }.errors)
        vm.save() // only the account is missing now: it alone is marked, and it shakes again
        val one = vm.await { it.shake == 2 }
        assertEquals(setOf(AddRules.Missing.ACCOUNT), one.errors)
        assertEquals(0, db.txnDao().count())
        vm.pickAccount(AddSheet.AccountPaid, hdfc)
        assertTrue(vm.await { it.account != null }.errors.isEmpty())
        vm.save()
        withTimeout(10_000) { while (db.txnDao().count() < 1) kotlinx.coroutines.yield() }
        assertEquals(hdfc, db.txnDao().between("2026-01-01", "2026-12-31").single().accountId)
    }

    @Test fun aTransferWithTheSameAccountOnBothSidesIsBlocked() = runBlocking {
        val (hdfc, cash) = accounts()
        val vm = model()
        vm.openAdd()
        vm.setMode(AddMode.TRANSFER)
        type(vm, "5000")
        vm.await { it.accounts.size == 2 && it.amount != null }
        vm.pickAccount(AddSheet.AccountFrom, hdfc)
        vm.save()
        assertEquals(setOf(AddRules.Missing.TWO_ACCOUNTS), vm.await { it.errors.isNotEmpty() }.errors)
        vm.pickAccount(AddSheet.AccountTo, cash)
        assertTrue(vm.await { it.to != null }.errors.isEmpty())
        assertEquals(0, db.txnDao().count())
    }

    @Test fun theExpressionGrammarIsLive() = runBlocking {
        val vm = model()
        type(vm, "120+80-5")
        assertEquals(Money(19_500), vm.await { it.amount == Money(19_500) }.amount)
        vm.key("+")
        vm.key("+") // a doubled operator is ignored
        // Wait for the operator itself: any earlier state also has an expression.
        assertEquals("120+80-5+", vm.await { it.expression.endsWith("+") }.expression)
    }

    @Test fun theFormSurvivesProcessDeath() = runBlocking {
        val handle = SavedStateHandle()
        val first = model(handle)
        first.await { it.grid.isNotEmpty() }
        first.openAdd()
        first.pickCategory(categoryId("food"))
        type(first, "42.5")
        first.setNote("with Asha")
        first.setDate(LocalDate.parse("2026-08-09"))
        // The process dies: only what the SavedStateHandle persisted is carried over.
        val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
        val second = model(restored).await { it.category != null && it.amount != null }
        assertTrue(second.open)
        assertEquals("42.5", second.expression)
        assertEquals(Money(4_250), second.amount)
        assertEquals("Food", second.category?.name)
        assertEquals("with Asha", second.note)
        assertEquals(LocalDate.parse("2026-08-09"), second.date)
    }

    /** C-29 for edit mode: a process death while editing restores the edit, still editing the same row. */
    @Test fun anEditSurvivesProcessDeath() = runBlocking {
        val repo = TransactionRepository(db, clock, ids)
        repo.save(TransactionDraft("e", AddMode.EXPENSE, Money(19_000), categoryId = categoryId("food"), accountId = accounts().first))
        val handle = SavedStateHandle()
        val first = model(handle)
        first.openEdit("e")
        first.await { it.editing && it.amount != null }
        first.key("0")
        val restored = model(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
        val second = restored.await { it.editing && it.amount != null }
        assertTrue(second.open)
        assertEquals(Money(190_000), second.amount)
        restored.save()
        withTimeout(10_000) { while (db.txnDao().get("e")!!.amountMinor != 190_000L) kotlinx.coroutines.yield() }
        assertEquals(1, db.txnDao().count())
    }

    @Test fun aRestoredPageSavesUnderTheSameIdSoNothingIsDuplicated() = runBlocking {
        val handle = SavedStateHandle()
        val first = model(handle)
        val (hdfc, _) = accounts()
        first.await { it.grid.isNotEmpty() }
        first.pickCategory(categoryId("groceries"))
        first.pickAccount(AddSheet.AccountPaid, hdfc)
        type(first, "100")
        first.await { it.amount != null && it.account != null }
        first.save()
        withTimeout(10_000) { while (db.txnDao().count() < 1) kotlinx.coroutines.yield() }
        // A stale copy of the pre-save state (the system restored the page after the save committed) saves again.
        val stale = SavedStateHandle(mapOf("draft" to handle.get<String>("draft"), "expr" to "100", "cat" to categoryId("groceries"), "acct" to hdfc))
        stale["draft"] = db.txnDao().between("2026-01-01", "2026-12-31").single().id
        val second = model(stale)
        second.await { it.amount != null && it.category != null && it.account != null }
        second.save()
        kotlinx.coroutines.delay(300)
        assertEquals(1, db.txnDao().count())
    }

    @Test fun aDoubleTapOnSaveWritesOneRow() = runBlocking {
        val vm = model()
        val (hdfc, _) = accounts()
        vm.await { it.grid.isNotEmpty() }
        vm.pickCategory(categoryId("groceries"))
        vm.pickAccount(AddSheet.AccountPaid, hdfc)
        type(vm, "100")
        vm.await { it.amount != null && it.category != null && it.account != null }
        vm.save()
        vm.save()
        vm.save()
        kotlinx.coroutines.delay(500)
        assertEquals(1, db.txnDao().count())
    }

    @Test fun savingResetsThePageForTheNextEntry() = runBlocking {
        val vm = model()
        val (hdfc, _) = accounts()
        vm.await { it.grid.isNotEmpty() }
        vm.pickCategory(categoryId("groceries"))
        vm.pickAccount(AddSheet.AccountPaid, hdfc)
        type(vm, "100")
        vm.await { it.amount != null && it.category != null && it.account != null }
        val effect = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).async { vm.effectFlow.first() }
        vm.save()
        val saved = assertIs<AddEffect.Saved>(withTimeout(10_000) { effect.await() })
        assertEquals(Money(10_000), saved.summary.amount)
        val after = vm.await { it.expression.isEmpty() }
        assertEquals(false, after.open) // P7: the sheet closes where it was opened
        assertNull(after.category)
        assertNull(after.account) // a new entry starts with no account picked
        assertEquals(AddMode.EXPENSE, after.mode)
        vm.pickCategory(categoryId("groceries"))
        vm.pickAccount(AddSheet.AccountPaid, hdfc)
        type(vm, "50")
        vm.await { it.amount == Money(5_000) && it.category != null && it.account != null }
        vm.save()
        withTimeout(10_000) { while (db.txnDao().count() < 2) kotlinx.coroutines.yield() }
        assertEquals(2, db.txnDao().count()) // a new entry gets a new id
    }

    @Test fun switchingTabsClearsTheCategoryButKeepsTheAmount() = runBlocking {
        val vm = model()
        vm.await { it.grid.isNotEmpty() }
        vm.pickCategory(categoryId("food"))
        type(vm, "75")
        vm.setMode(AddMode.INCOME)
        val s = vm.await { it.mode == AddMode.INCOME }
        assertNull(s.category)
        assertEquals(Money(7_500), s.amount)
        assertTrue(s.grid.all { it.kind == app.pennypulse.domain.model.CategoryKind.INCOME })
    }

    private suspend fun accounts(): Pair<String, String> {
        val accounts = AccountRepository(db, clock, ids)
        return accounts.save(null, "HDFC", "tabler:building-bank", "bank", 1_240_000) to accounts.save(null, "Cash", "tabler:cash", "cash", 50_000)
    }

    /** P7 §0.2.1: Edit opens the same logger prefilled, type fixed, for each kind of transaction. */
    @Test fun editPrefillsAnExpenseAnIncomeAndATransfer() = runBlocking {
        val (hdfc, cash) = accounts()
        val repo = TransactionRepository(db, clock, ids)
        repo.save(
            TransactionDraft(
                "e",
                AddMode.EXPENSE,
                Money(26_050),
                categoryId = categoryId("food"),
                accountId = hdfc,
                date = LocalDate.parse("2026-08-09"),
                note = "Dinner order",
            ),
        )
        repo.save(TransactionDraft("i", AddMode.INCOME, Money(2_625_000), categoryId = categoryId("salary"), accountId = cash))
        repo.save(TransactionDraft("t", AddMode.TRANSFER, Money(500_000), fromAccountId = hdfc, toAccountId = cash))
        val vm = model()

        vm.openEdit("e")
        // Fields arrive through several flows; wait for the whole prefill rather than the first frame that is open.
        val e = vm.await { it.open && it.editing && it.note == "Dinner order" && it.account != null && it.category != null }
        assertEquals(AddMode.EXPENSE, e.mode)
        assertEquals("260.5", e.expression)
        assertEquals("Food", e.category?.name)
        assertEquals(hdfc, e.account?.account?.id)
        assertEquals(LocalDate.parse("2026-08-09"), e.date)
        assertEquals("Dinner order", e.note)
        vm.setMode(AddMode.INCOME) // the type can't change while editing
        assertEquals(AddMode.EXPENSE, vm.await { it.editing }.mode)

        vm.close()
        vm.await { !it.open }
        vm.openEdit("i")
        val i = vm.await { it.open && it.mode == AddMode.INCOME && it.expression == "26250" && it.note.isEmpty() && it.account?.account?.id == cash }
        assertEquals("26250", i.expression)
        assertEquals("Salary", i.category?.name)
        assertEquals(LocalDate.parse("2026-08-11"), vm.await { it.open && it.date == LocalDate.parse("2026-08-11") }.date)

        vm.close()
        vm.await { !it.open }
        vm.openEdit(db.txnDao().get("t")!!.transferPeerTxnId!!) // either leg opens the pair
        val t = vm.await { it.open && it.mode == AddMode.TRANSFER && it.from != null && it.to != null && it.amount == Money(500_000) }
        assertTrue(t.editing)
        assertEquals(hdfc to cash, t.from!!.account.id to t.to!!.account.id)
        assertTrue(t.missing.isEmpty())
    }

    /** P17 part B: the edit screen shows the row's time line; a time picked in the sheet saves as the user's exact time. */
    @Test fun anEditShowsTheTimeLineAndSavesAPickedTimeAsTheUsers() = runBlocking {
        val (hdfc, _) = accounts()
        TransactionRepository(db, clock, ids).save(TransactionDraft("e", AddMode.EXPENSE, Money(19_000), categoryId = categoryId("food"), accountId = hdfc))
        val vm = model()
        assertEquals(null, vm.state.value.time, "a new entry has no time line")
        vm.openEdit("e")
        val opened = vm.await { it.editing && it.time != null && it.category != null && it.account != null }
        assertEquals(app.pennypulse.domain.behaviour.TimeBasis.LOGGING, opened.time!!.basis)
        vm.setTime(java.time.LocalTime.of(12, 50))
        assertEquals(java.time.LocalTime.of(12, 50), vm.await { it.time?.basis == app.pennypulse.domain.behaviour.TimeBasis.USER_EXACT }.time!!.clock)
        val effect = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).async { vm.effectFlow.first() }
        vm.save()
        assertEquals(AddEffect.Updated, withTimeout(10_000) { effect.await() })
        assertEquals("user_exact", db.txnDao().get("e")!!.timeBasis)
    }

    @Test fun savingAnEditRewritesTheRowClosesTheLoggerAndSaysUpdated() = runBlocking {
        val (hdfc, cash) = accounts()
        TransactionRepository(db, clock, ids).save(TransactionDraft("e", AddMode.EXPENSE, Money(19_000), categoryId = categoryId("food"), accountId = hdfc))
        val vm = model()
        vm.openEdit("e")
        vm.await { it.editing && it.account != null }
        vm.key("del")
        vm.pickAccount(AddSheet.AccountPaid, cash)
        vm.setNote("with Asha")
        vm.await { it.account?.account?.id == cash && it.note == "with Asha" }
        val effect = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).async { vm.effectFlow.first() }
        vm.save()
        assertEquals(AddEffect.Updated, withTimeout(10_000) { effect.await() })
        val row = db.txnDao().get("e")!!
        assertEquals(1_900L, row.amountMinor)
        assertEquals(cash, row.accountId)
        assertEquals("with Asha", row.note)
        assertEquals(1, db.txnDao().count()) // an edit never adds a row
        assertEquals(false, vm.await { !it.open }.open)
    }

    @Test fun theLoggerOpensFreshEachTimeAndClosesWithoutSaving() = runBlocking {
        val vm = model()
        vm.openAdd()
        vm.pickCategory(categoryId("food"))
        type(vm, "75")
        vm.await { it.open && it.amount != null }
        vm.close()
        assertEquals(false, vm.await { !it.open }.open)
        vm.openAdd()
        val fresh = vm.await { it.open && it.expression.isEmpty() }
        assertNull(fresh.category)
        assertEquals(false, fresh.editing)
        assertEquals(0, db.txnDao().count())
    }

    @Test fun aTransferNeedsTwoDifferentAccounts() = runBlocking {
        val (a, b) = accounts()
        val vm = model()
        vm.setMode(AddMode.TRANSFER)
        type(vm, "5000")
        // P7: nothing is preselected; until both sides are picked the transfer can't be saved.
        val empty = vm.await { it.accounts.size == 2 && it.amount != null }
        assertNull(empty.from)
        assertNull(empty.to)
        assertEquals(setOf(AddRules.Missing.TWO_ACCOUNTS), empty.missing)
        vm.pickAccount(AddSheet.AccountFrom, a)
        vm.pickAccount(AddSheet.AccountTo, b)
        val s = vm.await { it.from != null && it.to != null && it.amount != null }
        assertTrue(s.missing.isEmpty())
        assertTrue(s.from!!.account.id != s.to!!.account.id)
        vm.pickAccount(AddSheet.AccountTo, s.from!!.account.id) // picking the other side's account swaps, never equal
        val swapped = vm.await { it.to?.account?.id == s.from!!.account.id }
        assertTrue(swapped.from!!.account.id != swapped.to!!.account.id)
        assertEquals(setOf(a, b), setOf(swapped.from!!.account.id, swapped.to!!.account.id))
    }

    @Test fun anAmountOverTheCapIsRefusedAndFlagged() = runBlocking {
        val vm = model()
        type(vm, "9999999999") // ₹99,99,99,999: exactly the cap
        assertEquals(Money.MAX_ENTRY, vm.await { it.amount == Money.MAX_ENTRY }.amount)
        vm.key("9")
        val s = vm.await { it.capHit }
        assertEquals("9999999999", s.expression)
        assertEquals(Money.MAX_ENTRY, s.amount)
    }

    @Test fun theCatchUpEntryOpensDatedYesterdayAndARestoreKeepsWhatTheUserChose() = runBlocking {
        val handle = SavedStateHandle()
        val vm = model(handle)
        vm.openAdd(catchUp = true)
        val s = vm.await { it.open && it.grid.isNotEmpty() }
        assertEquals(LocalDate.parse("2026-08-10"), s.date)
        vm.setDate(LocalDate.parse("2026-08-11")) // the user changes it back to today...
        // ...and a restored logger does not re-apply the catch-up preset over what they chose.
        val restored = model(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
        assertEquals(LocalDate.parse("2026-08-11"), restored.await { it.open && it.grid.isNotEmpty() }.date)
    }

    /** P7 §0.4.1 / §0.4.3: a category or account created from the logger's pickers comes back selected, and the picker closes. */
    @Test fun aCategoryOrAccountCreatedFromThePickersIsSelected() = runBlocking {
        val (_, cash) = accounts()
        val vm = model()
        vm.openAdd()
        vm.openSheet(AddSheet.Categories)
        vm.categoryCreated(categoryId("health"))
        val c = vm.await { it.category != null }
        assertEquals("Health", c.category?.name)
        assertNull(c.sheet)
        vm.openSheet(AddSheet.AccountPaid)
        vm.accountCreated(cash)
        val a = vm.await { it.account != null }
        assertEquals(cash, a.account?.account?.id)
        assertNull(a.sheet)
        vm.setMode(AddMode.TRANSFER)
        vm.openSheet(AddSheet.AccountTo) // from a transfer's "To" picker, it lands on the To side
        vm.accountCreated(cash)
        assertEquals(cash, vm.await { it.to != null }.to?.account?.id)
    }

    /** S-ON-6: after "Create my budget" the logger opens with the first chosen category selected. */
    @Test fun theOnboardingHandOffOpensWithTheCategorySelected() = runBlocking {
        val vm = model()
        vm.openAdd(categoryId = categoryId("food"))
        assertEquals("Food", vm.await { it.open && it.category != null }.category?.name)
    }

    // A7 (P10 part A): the "Check before saving" dialog around a manual save (S4-C1, LLD 06 §8).

    /** Five lunches around ₹240-260 under Food, no note, and the stats built from them. */
    private suspend fun lunchHistory(): Pair<String, String> {
        val (hdfc, _) = accounts()
        val food = categoryId("food")
        val repo = TransactionRepository(db, clock, ids)
        repeat(5) { repo.save(TransactionDraft("h$it", AddMode.EXPENSE, Money(24_000 + it * 500L), categoryId = food, accountId = hdfc)) }
        StatsUpdater(RuleStatsRepository(db), DomainEventBus(), clock).rebuild()
        return hdfc to food
    }

    private suspend fun ready(hdfc: String, food: String, rupees: String): AddViewModel {
        val vm = model()
        vm.openAdd()
        vm.await { it.open && it.picker.isNotEmpty() && it.accounts.size == 2 }
        vm.pickCategory(food)
        vm.pickAccount(AddSheet.AccountPaid, hdfc)
        type(vm, rupees)
        vm.await { it.category != null && it.account != null && it.amount == Money(rupees.toLong() * 100) }
        return vm
    }

    private suspend fun rows(n: Int) = withTimeout(10_000) {
        while (db.txnDao().count() < n) kotlinx.coroutines.yield()
        db.txnDao().between("2026-01-01", "2026-12-31")
    }

    @Test fun aClearlyWrongAmountOpensTheCheckAndWritesNothing() = runBlocking {
        val (hdfc, food) = lunchHistory()
        val vm = ready(hdfc, food, "2400")
        vm.save()
        val d = vm.await { it.check != null }.check!!
        assertEquals(Money(240_000), d.amount)
        assertEquals(Money(24_000), d.fixAmount)
        assertEquals(food, d.fixCategory.id)
        assertTrue(d.fixPicked, "the fix is the chosen row")
        assertEquals(5, db.txnDao().count())
        vm.dismissCheck()
        assertNull(vm.await { it.check == null }.check)
        assertTrue(vm.state.value.open, "closing the dialog leaves the logger as it was")
        assertEquals(5, db.txnDao().count())
    }

    @Test fun aNormalAmountNeverSeesTheCheck() = runBlocking {
        val (hdfc, food) = lunchHistory()
        val vm = ready(hdfc, food, "262")
        vm.save()
        assertEquals(1, rows(6).count { it.amountMinor == 26_200L })
        assertNull(vm.state.value.check)
    }

    @Test fun theFixSavesTheSuggestedAmount() = runBlocking {
        val (hdfc, food) = lunchHistory()
        val vm = ready(hdfc, food, "2400")
        vm.save()
        vm.await { it.check != null }
        vm.saveCheck()
        assertEquals(6, rows(6).count { it.amountMinor in 24_000L..26_000L })
        assertEquals(0, db.ruleDao().suppressionCount())
    }

    @Test fun itsRightSavesAsItIsAndIsNotAskedAgain() = runBlocking {
        val (hdfc, food) = lunchHistory()
        val vm = ready(hdfc, food, "2400")
        vm.save()
        vm.await { it.check != null }
        vm.pickCheck(false)
        vm.await { it.check?.fixPicked == false }
        vm.saveCheck()
        assertEquals(1, rows(6).count { it.amountMinor == 240_000L })
        assertEquals(1, db.ruleDao().suppressionCount())
        val again = ready(hdfc, food, "2400")
        again.save()
        assertEquals(2, rows(7).count { it.amountMinor == 240_000L })
        assertNull(again.state.value.check)
    }

    @Test fun theGateKeyAndTheSettingSwitchItOff() = runBlocking {
        val (hdfc, food) = lunchHistory()
        gateOn.value = false
        ready(hdfc, food, "2400").save()
        rows(6)
        gateOn.value = true
        afterLog.value = AfterLogPrefs(checkUnusualAmounts = false)
        ready(hdfc, food, "2400").save()
        assertEquals(2, rows(7).count { it.amountMinor == 240_000L })
    }

    /** S4-C9: an edit is checked again only if its amount or category changed. */
    @Test fun anEditIsCheckedOnlyWhenTheAmountOrCategoryChanges() = runBlocking {
        val (hdfc, food) = lunchHistory()
        TransactionRepository(db, clock, ids).save(TransactionDraft("w", AddMode.EXPENSE, Money(240_000), categoryId = food, accountId = hdfc))
        val vm = model()
        vm.openEdit("w")
        vm.await { it.open && it.editing && it.amount != null && it.picker.isNotEmpty() }
        vm.setNote("team lunch")
        vm.await { it.note == "team lunch" }
        vm.save()
        withTimeout(10_000) { while (db.txnDao().get("w")!!.note != "team lunch") kotlinx.coroutines.yield() }
        assertNull(vm.state.value.check)
        vm.await { !it.open } // the first edit closed the logger; waiting for it to reopen below is what proves the prefill is in
        vm.openEdit("w")
        vm.await { it.open && it.editing && it.amount != null }
        vm.key("0")
        vm.await { it.amount == Money(2_400_000) }
        vm.save()
        assertEquals(Money(24_000), vm.await { it.check != null }.check?.fixAmount)
    }

    // B4 (P10 part B): what a save tells the toast, and when (S4-C2, S4-C9).

    private suspend fun saveOne(vm: AddViewModel): AddEffect = withTimeout(10_000) {
        vm.save()
        vm.effectFlow.first()
    }

    @Test fun aNewSaveGetsThePulseAndThePostLogLine() = runBlocking {
        val (hdfc, _) = accounts()
        postLogCard = PostLogCard.Warning("Food", 82, 80)
        val effect = saveOne(ready(hdfc, categoryId("food"), "262")) as AddEffect.Saved
        assertEquals(PostLogCard.Warning("Food", 82, 80), effect.card)
        assertTrue(effect.pulse)
        assertEquals(listOf(db.txnDao().between("2026-01-01", "2026-12-31").single().id), asked, "it asked the slot about exactly this save")
    }

    @Test fun aSaveWithNoLineStillPulses() = runBlocking {
        val (hdfc, _) = accounts()
        val effect = saveOne(ready(hdfc, categoryId("food"), "262")) as AddEffect.Saved
        assertNull(effect.card)
        assertTrue(effect.pulse)
    }

    @Test fun aBackfilledSaveGetsNeitherALineNorAPulse() = runBlocking {
        val (hdfc, _) = accounts()
        postLogCard = PostLogCard.Warning("Food", 82, 80)
        val vm = ready(hdfc, categoryId("food"), "262")
        vm.setDate(LocalDate.parse("2026-08-10"))
        vm.await { it.date == LocalDate.parse("2026-08-10") }
        val effect = saveOne(vm) as AddEffect.Saved
        assertNull(effect.card)
        assertEquals(false, effect.pulse)
        assertTrue(asked.isEmpty())
    }

    @Test fun aTransferGetsNeitherALineNorAPulse() = runBlocking {
        val (hdfc, cash) = accounts()
        postLogCard = PostLogCard.Warning("Food", 82, 80)
        val vm = model()
        vm.openAdd()
        vm.setMode(AddMode.TRANSFER)
        type(vm, "5000")
        vm.await { it.accounts.size == 2 && it.amount != null }
        vm.pickAccount(AddSheet.AccountFrom, hdfc)
        vm.pickAccount(AddSheet.AccountTo, cash)
        vm.await { it.from != null && it.to != null }
        val effect = saveOne(vm) as AddEffect.Saved
        assertNull(effect.card)
        assertEquals(false, effect.pulse)
        assertTrue(asked.isEmpty())
    }

    @Test fun anEditAnnouncesAnUpdateWithNoLine() = runBlocking {
        val (hdfc, _) = accounts()
        TransactionRepository(db, clock, ids).save(TransactionDraft("w", AddMode.EXPENSE, Money(26_000), categoryId = categoryId("food"), accountId = hdfc))
        postLogCard = PostLogCard.Warning("Food", 82, 80)
        val vm = model()
        vm.openEdit("w")
        vm.await { it.editing && it.amount != null }
        vm.setNote("lunch")
        vm.await { it.note == "lunch" }
        assertEquals(AddEffect.Updated, saveOne(vm))
        assertTrue(asked.isEmpty())
    }
}
