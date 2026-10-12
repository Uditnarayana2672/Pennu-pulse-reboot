package app.pennypulse.feature.accounts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

private class TestAccountsStore : AccountsStore {
    val items = MutableStateFlow<List<AccountWithBalance>>(emptyList())
    var saves = 0
    var balancePassed: Long? = null
    var error: IllegalStateException? = null
    var gate: CompletableDeferred<Unit>? = null
    var archives = 0

    override fun observeAccountsWithBalances() = items

    override suspend fun save(id: String?, name: String, icon: String, type: String, balanceMinor: Long?): String {
        saves++
        balancePassed = balanceMinor
        gate?.await()
        error?.let { throw it }
        return id ?: "created-account"
    }

    override suspend fun archiveAccount(id: String) {
        archives++
    }
    override suspend fun restoreAccount(id: String) = Unit
    override suspend fun deleteAccount(id: String): Unit = error("12 transactions still point at it")
}

@OptIn(ExperimentalCoroutinesApi::class)
class AccountsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = TestAccountsStore()
    private val models = mutableListOf<AccountsViewModel>()
    private val icons = object : IconCatalogRepository {
        override suspend fun search(query: String, kind: CategoryKind?): List<IconChoice> = emptyList()
        override suspend fun all(): List<IconChoice> = emptyList()
    }

    @Before fun setMain() = Dispatchers.setMain(dispatcher)

    @After fun resetMain() {
        models.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private fun TestScope.model(saved: SavedStateHandle = SavedStateHandle()): AccountsViewModel {
        val vm = AccountsViewModel(store, icons, saved)
        models += vm
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        runCurrent()
        return vm
    }

    @Test fun failedSaveKeepsFieldsErrorAndAllowsRetry() = runTest(dispatcher) {
        val vm = model()
        vm.openNew()
        vm.name("Travel wallet")
        vm.balance("123.45")
        vm.type("wallet")
        store.error = IllegalStateException("An active account already exists")
        vm.save()
        runCurrent()
        val form = assertNotNull(vm.state.value.form)
        assertEquals("Travel wallet", form.name)
        assertEquals("123.45", form.balance)
        assertEquals("wallet", form.type)
        assertEquals(store.error?.message, form.error)
        assertFalse(vm.state.value.busy)
        store.error = null
        vm.save()
        runCurrent()
        assertEquals(2, store.saves)
        assertEquals(12345L, store.balancePassed)
        assertNull(vm.state.value.form)
        assertEquals("created-account", vm.createdEvents.first())
    }

    @Test fun doubleTapWhileSaveSuspendedWritesOnceAndFreezesForm() = runTest(dispatcher) {
        val vm = model()
        vm.openNew()
        vm.name("Cash")
        vm.balance("1.23")
        store.gate = CompletableDeferred()
        vm.save()
        vm.save()
        runCurrent()
        assertEquals(1, store.saves)
        assertTrue(vm.state.value.busy)
        vm.name("Ignored")
        vm.close()
        vm.openNew()
        runCurrent()
        assertEquals("Cash", vm.state.value.form?.name)
        store.gate?.complete(Unit)
        runCurrent()
        assertFalse(vm.state.value.busy)
        assertNull(vm.state.value.form)
        assertEquals(123L, store.balancePassed)
    }

    @Test fun blankNameAndInvalidPaiseNeverReachRepository() = runTest(dispatcher) {
        val vm = model()
        vm.openNew()
        vm.save()
        runCurrent()
        assertEquals(R.string.name_required, vm.state.value.form?.errorResource)
        vm.name("Cash")
        vm.balance("1.001")
        vm.save()
        runCurrent()
        assertEquals(R.string.balance_invalid, vm.state.value.form?.errorResource)
        assertEquals(0, store.saves)
        assertFalse(vm.state.value.busy)
    }

    private val item = AccountWithBalance(
        AccountEntity(
            id = "a",
            userId = "local",
            name = "Bank",
            nameNormalized = "bank",
            type = "bank",
            icon = "tabler:building-bank",
            createdAt = "2026-08-11T00:00:00Z",
            updatedAt = "2026-08-11T00:00:00Z",
        ),
        12345678901234567L,
        12,
    )

    @Test fun unchangedEditDoesNotWriteBalanceCorrection() = runTest(dispatcher) {
        val vm = model()
        vm.openEdit(item)
        runCurrent()
        assertEquals("123456789012345.67", vm.state.value.form?.balance)
        vm.name("Renamed bank")
        vm.save()
        runCurrent()
        assertEquals(1, store.saves)
        assertNull(store.balancePassed)
    }

    @Test fun changedEditPassesExactPaise() = runTest(dispatcher) {
        val vm = model()
        vm.openEdit(item)
        vm.balance("123456789012345.68")
        vm.save()
        runCurrent()
        assertEquals(12345678901234568L, store.balancePassed)
    }

    @Test fun blockedDeleteKeepsFormAndArchiveRemainsUsable() = runTest(dispatcher) {
        val vm = model()
        vm.openEdit(item)
        vm.delete()
        runCurrent()
        assertEquals("12 transactions still point at it", vm.state.value.form?.error)
        assertFalse(vm.state.value.busy)
        vm.archiveOrRestore()
        runCurrent()
        assertEquals(1, store.archives)
        assertNull(vm.state.value.form)
    }

    @Test fun recreationRestoresDraftAndOriginalBalance() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val vm = model(saved)
        vm.openEdit(item)
        vm.name("Edited bank")
        vm.balance("10.01")
        vm.type("wallet")
        vm.searchIcons("cash")
        runCurrent()
        val recreated = model(saved)
        assertEquals(vm.state.value.form, recreated.state.value.form)
        assertEquals(item.balanceMinor, recreated.state.value.form?.originalBalance)
    }
}
