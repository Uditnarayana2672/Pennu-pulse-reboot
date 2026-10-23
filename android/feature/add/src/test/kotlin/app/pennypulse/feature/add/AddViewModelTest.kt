package app.pennypulse.feature.add

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.repo.IdGenerator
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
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
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        runBlocking {
            val repo = RoomOnboardingRepository(db, clock)
            repo.create(OnboardingPlanner(clock, ids).plan(OnboardingDraft(Money(2_625_000), 28, OnboardingRules.COMP_SEED_SELECTION), repo.templates()))
        }
    }

    @After fun close() {
        Dispatchers.resetMain()
        db.close()
    }

    private fun model(handle: SavedStateHandle = SavedStateHandle()) = AddViewModel(
        TransactionRepository(db, clock, ids),
        RoomCategoryRepository(db, clock, ids),
        AccountRepository(db, clock, ids),
        clock,
        handle,
    )

    private suspend fun AddViewModel.await(what: (AddUiState) -> Boolean): AddUiState = withTimeout(10_000) { state.first(what) }

    private fun type(vm: AddViewModel, text: String) = text.forEach { vm.key(it.toString()) }

    private suspend fun categoryId(key: String) = db.categoryDao().allLive().first { it.templateKey == key }.id

    @Test fun theSaveButtonStatesTheReasonUntilAnAmountAndACategoryExist() = runBlocking {
        val vm = model()
        assertEquals(AddRules.BlockReason.PickCategory, (vm.await { it.grid.isNotEmpty() }.save as AddRules.SaveState.Blocked).reason)
        vm.pickCategory(categoryId("groceries"))
        assertEquals(AddRules.BlockReason.EnterAmount, (vm.await { it.category != null }.save as AddRules.SaveState.Blocked).reason)
        type(vm, "260")
        assertEquals(AddRules.SaveState.Ready(AddMode.EXPENSE, Money(26_000)), vm.await { it.amount != null }.save)
    }

    @Test fun theExpressionGrammarIsLive() = runBlocking {
        val vm = model()
        type(vm, "120+80-5")
        assertEquals(Money(19_500), vm.await { it.amount == Money(19_500) }.amount)
        vm.key("+")
        vm.key("+") // a doubled operator is ignored
        assertEquals("120+80-5+", vm.await { it.expression.isNotEmpty() }.expression)
    }

    @Test fun theFormSurvivesProcessDeath() = runBlocking {
        val handle = SavedStateHandle()
        val first = model(handle)
        first.await { it.grid.isNotEmpty() }
        first.pickCategory(categoryId("food"))
        type(first, "42.5")
        first.setMerchant("Chai Point")
        first.setNote("with Asha")
        first.toggleDetails()
        first.setBucket(Bucket.NEEDS)
        first.setInstrument(app.pennypulse.domain.budget.Instrument.UPI)
        // The process dies: only what the SavedStateHandle persisted is carried over.
        val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
        val second = model(restored).await { it.category != null && it.amount != null }
        assertEquals("42.5", second.expression)
        assertEquals(Money(4_250), second.amount)
        assertEquals("Food", second.category?.name)
        assertEquals("Chai Point", second.merchant)
        assertEquals("with Asha", second.note)
        assertTrue(second.detailsOpen)
        assertEquals(Bucket.NEEDS, second.effectiveBucket)
        assertTrue(second.bucketOverridden)
        assertEquals(app.pennypulse.domain.budget.Instrument.UPI, second.instrument)
    }

    @Test fun aRestoredPageSavesUnderTheSameIdSoNothingIsDuplicated() = runBlocking {
        val handle = SavedStateHandle()
        val first = model(handle)
        first.await { it.grid.isNotEmpty() }
        first.pickCategory(categoryId("groceries"))
        type(first, "100")
        first.await { it.amount != null }
        first.save()
        withTimeout(10_000) { while (db.txnDao().count() < 1) kotlinx.coroutines.yield() }
        // A stale copy of the pre-save state (the system restored the page after the save committed) saves again.
        val stale = SavedStateHandle(mapOf("draft" to handle.get<String>("draft"), "expr" to "100", "cat" to categoryId("groceries")))
        stale["draft"] = db.txnDao().between("2026-01-01", "2026-12-31").single().id
        val second = model(stale)
        second.await { it.amount != null && it.category != null }
        second.save()
        kotlinx.coroutines.delay(300)
        assertEquals(1, db.txnDao().count())
    }

    @Test fun aDoubleTapOnSaveWritesOneRow() = runBlocking {
        val vm = model()
        vm.await { it.grid.isNotEmpty() }
        vm.pickCategory(categoryId("groceries"))
        type(vm, "100")
        vm.await { it.amount != null && it.category != null }
        vm.save()
        vm.save()
        vm.save()
        kotlinx.coroutines.delay(500)
        assertEquals(1, db.txnDao().count())
    }

    @Test fun savingResetsThePageForTheNextEntry() = runBlocking {
        val vm = model()
        vm.await { it.grid.isNotEmpty() }
        vm.pickCategory(categoryId("groceries"))
        type(vm, "100")
        vm.await { it.amount != null && it.category != null }
        val effect = kotlinx.coroutines.CoroutineScope(Dispatchers.Default).async { vm.effectFlow.first() }
        vm.save()
        val saved = assertIs<AddEffect.Saved>(withTimeout(10_000) { effect.await() })
        assertEquals(Money(10_000), saved.summary.amount)
        val after = vm.await { it.expression.isEmpty() }
        assertNull(after.category)
        assertEquals(AddMode.EXPENSE, after.mode)
        vm.pickCategory(categoryId("groceries"))
        type(vm, "50")
        vm.await { it.amount == Money(5_000) && it.category != null }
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

    @Test fun whyChipsAppearOnlyForAWantsExpenseAndFollowTheBucketOverride() = runBlocking {
        val vm = model()
        vm.await { it.grid.isNotEmpty() }
        vm.pickCategory(categoryId("food")) // WANTS
        assertTrue(vm.await { it.category != null }.showWhy)
        vm.setBucket(Bucket.NEEDS)
        assertEquals(false, vm.await { it.bucketOverridden }.showWhy)
        vm.setBucket(Bucket.WANTS) // back to the default clears the override
        assertEquals(false, vm.await { it.category != null }.bucketOverridden)
    }

    @Test fun aTransferNeedsTwoDifferentAccounts() = runBlocking {
        val accounts = AccountRepository(db, clock, ids)
        val a = accounts.save(null, "HDFC", "tabler:building-bank", "bank", 1_240_000)
        val b = accounts.save(null, "Cash", "tabler:cash", "cash", 50_000)
        val vm = model()
        vm.setMode(AddMode.TRANSFER)
        type(vm, "5000")
        val s = vm.await { it.from != null && it.to != null && it.amount != null }
        assertEquals(AddRules.SaveState.Ready(AddMode.TRANSFER, Money(500_000)), s.save)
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

    @Test fun theCatchUpEntryOpensDatedYesterdayWithDetailsOpenAndOnlyOnce() = runBlocking {
        val handle = SavedStateHandle(mapOf("catchUp" to true))
        val vm = model(handle)
        val s = vm.await { it.grid.isNotEmpty() }
        assertEquals(java.time.LocalDate.parse("2026-08-10"), s.date)
        assertTrue(s.detailsOpen)
        vm.setDate(java.time.LocalDate.parse("2026-08-11")) // the user changes it back to today...
        // ...and a restored page does not re-apply the catch-up preset over what they chose.
        val restored = model(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
        assertEquals(java.time.LocalDate.parse("2026-08-11"), restored.await { it.grid.isNotEmpty() }.date)
    }
}
