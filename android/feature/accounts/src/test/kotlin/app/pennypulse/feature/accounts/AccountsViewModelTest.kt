package app.pennypulse.feature.accounts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.accounts.ArchiveAccountAction
import app.pennypulse.core.actions.accounts.CreateAccountAction
import app.pennypulse.core.actions.accounts.DeleteAccountAction
import app.pennypulse.core.actions.accounts.RestoreAccountAction
import app.pennypulse.core.actions.accounts.UpdateAccountAction
import app.pennypulse.domain.accounts.Account
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.accounts.AccountProblem
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.AccountWriter
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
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

private class TestAccounts :
    AccountReader,
    AccountWriter {
    val items = MutableStateFlow<List<AccountWithBalance>>(emptyList())
    var saves = 0
    var balancePassed: Long? = null
    var error: PennyError? = null
    var gate: CompletableDeferred<Unit>? = null
    var archives = 0

    override fun observeAccountsWithBalances() = items

    override suspend fun saveAccount(draft: AccountDraft): PennyResult<String> {
        saves++
        balancePassed = draft.balanceMinor
        gate?.await()
        return error?.let { PennyResult.Err(it) } ?: PennyResult.Ok(draft.id ?: "created-account")
    }

    override suspend fun archive(id: String): PennyResult<Unit> {
        archives++
        return PennyResult.Ok(Unit)
    }

    override suspend fun restore(id: String): PennyResult<Unit> = PennyResult.Ok(Unit)

    var deletes = 0
    var deleteResult: PennyResult<Unit> = PennyResult.Err(AccountProblem.IN_USE.state("12 transactions …", "12").toError())

    override suspend fun delete(id: String): PennyResult<Unit> {
        deletes++
        return deleteResult
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AccountsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val store = TestAccounts()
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
        val actions = setOf(
            CreateAccountAction(store),
            UpdateAccountAction(store),
            ArchiveAccountAction(store),
            RestoreAccountAction(store),
            DeleteAccountAction(store),
        )
        val vm = AccountsViewModel(store, ActionExecutor(SetActionCatalog(actions), PolicyEngine { GateDecision.Allowed }, NoReviewSink), icons, saved)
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
        store.error = AccountProblem.NAME_TAKEN.input("An active account named 'travel wallet' already exists", "travel wallet").toError()
        vm.save()
        runCurrent()
        val form = assertNotNull(vm.state.value.form)
        assertEquals("Travel wallet", form.name)
        assertEquals("123.45", form.balance)
        assertEquals("wallet", form.type)
        assertEquals(R.string.account_name_taken, form.errorResource)
        assertEquals(listOf("travel wallet"), form.errorArgs)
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
        Account(id = "a", name = "Bank", type = "bank", icon = "tabler:building-bank", isArchived = false),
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
        vm.askDelete()
        vm.delete()
        runCurrent()
        assertFalse(vm.state.value.form!!.confirmDelete, "a refused delete closes the question so its words show on the form")
        assertEquals(R.string.account_in_use, vm.state.value.form?.errorResource)
        assertEquals(listOf("12"), vm.state.value.form?.errorArgs)
        assertFalse(vm.state.value.busy)
        vm.archiveOrRestore()
        runCurrent()
        assertEquals(1, store.archives)
        assertNull(vm.state.value.form)
    }

    /** Udit, 17 Nov 2026: deleting asks first, like an entry does. The button only asks; "No" changes nothing; nothing deletes unasked. */
    @Test fun deleteAsksFirstAndNoDeletesNothing() = runTest(dispatcher) {
        val vm = model()
        vm.openEdit(item)
        vm.delete()
        runCurrent()
        assertEquals(0, store.deletes, "deleting without the question does nothing")
        vm.askDelete()
        runCurrent()
        assertTrue(vm.state.value.form!!.confirmDelete)
        vm.keep()
        runCurrent()
        assertFalse(vm.state.value.form!!.confirmDelete)
        assertEquals(0, store.deletes)
        vm.askDelete()
        runCurrent()
        store.deleteResult = PennyResult.Ok(Unit)
        vm.delete()
        runCurrent()
        assertEquals(1, store.deletes)
        assertNull(vm.state.value.form)
    }

    @Test fun aNewAccountHasNothingToDelete() = runTest(dispatcher) {
        val vm = model()
        vm.openNew()
        runCurrent()
        vm.askDelete()
        runCurrent()
        assertFalse(vm.state.value.form!!.confirmDelete)
    }

    @Test fun anUnexpectedFailureSaysCouldNotUpdate() = runTest(dispatcher) {
        val vm = model()
        vm.openNew()
        vm.name("Cash")
        vm.balance("1")
        store.error = PennyError.Unexpected("SQLiteException")
        vm.save()
        runCurrent()
        assertEquals(R.string.accounts_action_failed, vm.state.value.form?.errorResource)
        assertEquals(emptyList(), vm.state.value.form?.errorArgs)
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
