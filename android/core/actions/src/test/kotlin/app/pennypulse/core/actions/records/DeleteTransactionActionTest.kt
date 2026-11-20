package app.pennypulse.core.actions.records

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.port.TransactionDeleter
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.test.runTest

class DeleteTransactionActionTest {
    private val deleted = mutableListOf<String>()
    private val deleter =
        object : TransactionDeleter {
            override suspend fun deleteTransaction(id: String): PennyResult<Unit> =
                if (id == "missing") {
                    PennyResult.Err(PennyError.NotFound)
                } else {
                    deleted += id
                    PennyResult.Ok(Unit)
                }
        }
    private val executor = ActionExecutor(SetActionCatalog(setOf(DeleteTransactionAction(deleter))), PolicyEngine { GateDecision.Allowed }, NoReviewSink)
    private val confirmed = ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)

    @Test fun isDestructiveAndNotLockSafe() {
        val spec = DeleteTransactionAction(deleter).spec
        assertEquals(ActionKind.DESTRUCTIVE, spec.kind)
        assertEquals("delete_transaction", spec.name.value)
        assertFalse(spec.lockSafe)
    }

    @Test fun withoutTheDialogNothingIsDeleted() =
        runTest {
            val result = executor.run<Unit>(DeleteTransactionAction.NAME, "t1")
            assertEquals(PennyResult.Err(PennyError.NeedsConfirmation("confirm_delete_transaction")), result)
            assertEquals(emptyList(), deleted)
        }

    @Test fun theDialogDeletesThatTransaction() =
        runTest {
            assertEquals(PennyResult.Ok(Unit), executor.run<Unit>(DeleteTransactionAction.NAME, "t1", confirmed))
            assertEquals(listOf("t1"), deleted)
        }

    @Test fun aMissingTransactionIsNotFound() =
        runTest {
            assertEquals(PennyResult.Err(PennyError.NotFound), executor.run<Unit>(DeleteTransactionAction.NAME, "missing", confirmed))
        }
}
