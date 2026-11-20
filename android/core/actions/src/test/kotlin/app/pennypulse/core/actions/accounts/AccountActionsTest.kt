package app.pennypulse.core.actions.accounts

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.domain.accounts.Account
import app.pennypulse.domain.accounts.AccountDraft
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.AccountWriter
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class AccountActionsTest {
    private val calls = mutableListOf<String>()
    private val accounts =
        object : AccountReader, AccountWriter {
            override fun observeAccountsWithBalances(): Flow<List<AccountWithBalance>> =
                flowOf(listOf(AccountWithBalance(Account("a1", "Bank", "bank", null, isArchived = false), 1_234_500, 3)))

            override suspend fun saveAccount(draft: AccountDraft): PennyResult<String> = ok("save ${draft.id}", draft.id ?: "new-id")

            override suspend fun archive(id: String): PennyResult<Unit> = ok("archive $id", Unit)

            override suspend fun restore(id: String): PennyResult<Unit> = ok("restore $id", Unit)

            override suspend fun delete(id: String): PennyResult<Unit> = ok("delete $id", Unit)

            private fun <T> ok(
                call: String,
                value: T,
            ): PennyResult<T> {
                calls += call
                return PennyResult.Ok(value)
            }
        }

    private val all =
        listOf(
            CreateAccountAction(accounts),
            UpdateAccountAction(accounts),
            ArchiveAccountAction(accounts),
            RestoreAccountAction(accounts),
            DeleteAccountAction(accounts),
            ListAccountsAction(accounts),
            GetBalanceAction(accounts),
        )
    private val executor = ActionExecutor(SetActionCatalog(all.toSet()), PolicyEngine { GateDecision.Allowed }, NoReviewSink)

    @Test fun specsMatchTheApprovedTable() {
        val kinds = all.associate { it.spec.name.value to it.spec.kind }
        assertEquals(
            mapOf(
                "create_account" to ActionKind.WRITE,
                "update_account" to ActionKind.WRITE,
                "archive_account" to ActionKind.WRITE,
                "restore_account" to ActionKind.WRITE,
                "delete_account" to ActionKind.DESTRUCTIVE,
                "list_accounts" to ActionKind.READ,
                "get_balance" to ActionKind.READ,
            ),
            kinds,
        )
        assertTrue(all.none { it.spec.lockSafe })
        assertEquals(FeatureKey.READS_BASIC, GetBalanceAction(accounts).spec.featureKey)
        assertEquals(Sensitivity.CORE, GetBalanceAction(accounts).spec.outputFields.single().sensitivity)
        val list = ListAccountsAction(accounts).spec.outputFields.associate { it.key to it.sensitivity }
        assertEquals(Sensitivity.CORE, list["name"], "account names are CORE")
        assertEquals(Sensitivity.CORE, list["balance"], "balances are CORE")
    }

    @Test fun createAndUpdateReturnTheId() =
        runTest {
            assertEquals(PennyResult.Ok("new-id"), executor.run<String>(CreateAccountAction.NAME, AccountDraft(null, "Cash", "i", "cash", 0)))
            assertEquals(PennyResult.Ok("a1"), executor.run<String>(UpdateAccountAction.NAME, AccountDraft("a1", "Bank", "i", "bank", null)))
            assertEquals(listOf("save null", "save a1"), calls)
        }

    @Test fun createAndUpdateRefuseTheOthersInput() =
        runTest {
            assertIs<PennyResult.Err>(executor.run<String>(CreateAccountAction.NAME, AccountDraft("a1", "Cash", "i", "cash", 0)))
            assertIs<PennyResult.Err>(executor.run<String>(CreateAccountAction.NAME, AccountDraft(null, "Cash", "i", "cash", null)))
            assertIs<PennyResult.Err>(executor.run<String>(UpdateAccountAction.NAME, AccountDraft(null, "Cash", "i", "cash", 0)))
            assertTrue(calls.isEmpty())
        }

    @Test fun deleteAsksFirstAndRunsOnceConfirmed() =
        runTest {
            assertIs<PennyError.NeedsConfirmation>((executor.run<Unit>(DeleteAccountAction.NAME, "a1") as PennyResult.Err).error)
            assertTrue(calls.isEmpty())
            val confirmed = ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)
            assertEquals(PennyResult.Ok(Unit), executor.run<Unit>(DeleteAccountAction.NAME, "a1", confirmed))
            assertEquals(listOf("delete a1"), calls)
        }

    @Test fun archiveAndRestoreReachTheWriter() =
        runTest {
            executor.run<Unit>(ArchiveAccountAction.NAME, "a1")
            executor.run<Unit>(RestoreAccountAction.NAME, "a1")
            assertEquals(listOf("archive a1", "restore a1"), calls)
        }

    @Test fun readsGiveTheListAndOneBalance() =
        runTest {
            assertEquals(PennyResult.Ok(1_234_500L), executor.run<Long>(GetBalanceAction.NAME, "a1"))
            assertEquals(PennyResult.Err(PennyError.NotFound), executor.run<Long>(GetBalanceAction.NAME, "nope"))
            val list = (executor.run<List<AccountWithBalance>>(ListAccountsAction.NAME, Unit) as PennyResult.Ok).value
            assertEquals(listOf("a1"), list.map { it.account.id })
        }

    @Test fun aSpokenAccountWriteNeverRunsDirectly() =
        runTest {
            val result = executor.execute(ArchiveAccountAction.NAME, "a1", ActionContext(Channel.CHAT, locked = false))
            assertFalse(result is PennyResult.Ok && result.value == Unit && calls.isNotEmpty())
            assertTrue(calls.isEmpty())
        }
}
