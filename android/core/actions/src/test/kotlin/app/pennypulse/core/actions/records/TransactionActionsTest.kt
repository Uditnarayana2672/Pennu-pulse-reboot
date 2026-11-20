package app.pennypulse.core.actions.records

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.Proposed
import app.pennypulse.core.actions.ReviewSink
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.SaveSummary
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.budget.TxnEdit
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.TransactionWriter
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class TransactionActionsTest {
    private val saved = mutableListOf<TransactionDraft>()
    private val edited = mutableListOf<Pair<String, TxnEdit>>()
    private val summary = SaveSummary(AddMode.EXPENSE, Money(26_000), "Food", "HDFC", null, Money(36_000), 4, duplicate = false)
    private val writer =
        object : TransactionWriter {
            override suspend fun saveTransaction(draft: TransactionDraft): PennyResult<SaveSummary> {
                saved += draft
                return PennyResult.Ok(summary)
            }

            override suspend fun editTransaction(
                id: String,
                edit: TxnEdit,
            ): PennyResult<Unit> {
                edited += id to edit
                return PennyResult.Ok(Unit)
            }
        }
    private val draft = TransactionDraft("d1", AddMode.EXPENSE, Money(26_000), categoryId = "food", accountId = "hdfc")

    private fun executor(sink: ReviewSink = NoReviewSink) =
        ActionExecutor(SetActionCatalog(setOf(LogTransactionAction(writer), EditTransactionAction(writer))), PolicyEngine { GateDecision.Allowed }, sink)

    @Test fun logTransactionIsALockSafeWriteWithAccountNamesCore() {
        val spec = LogTransactionAction(writer).spec
        assertEquals("log_transaction", spec.name.value)
        assertEquals(ActionKind.WRITE, spec.kind)
        assertTrue(spec.lockSafe, "quick-add works on the lock screen")
        val core = spec.outputFields.filter { it.sensitivity == Sensitivity.CORE }.map { it.key }.toSet()
        assertEquals(setOf("account_name", "to_account_name"), core)
    }

    @Test fun editTransactionIsAWriteThatIsNotLockSafe() {
        val spec = EditTransactionAction(writer).spec
        assertEquals("edit_transaction", spec.name.value)
        assertEquals(ActionKind.WRITE, spec.kind)
        assertFalse(spec.lockSafe)
    }

    @Test fun aManualLogSavesTheDraftAndReturnsTheSummary() =
        runTest {
            assertEquals(PennyResult.Ok(summary), executor().run<SaveSummary>(LogTransactionAction.NAME, draft))
            assertEquals(listOf(draft), saved)
        }

    @Test fun aLockedQuickAddStillSaves() =
        runTest {
            val locked = ActionContext(Channel.WIDGET, locked = true)
            assertEquals(PennyResult.Ok(summary), executor().run<SaveSummary>(LogTransactionAction.NAME, draft, locked))
            assertEquals(listOf(Channel.WIDGET), saved.map { it.channel }, "the channel reaches the save, so its event carries it")
        }

    @Test fun aLockedEditIsRefused() =
        runTest {
            val edit = EditTransactionInput("t1", TxnEdit(Money(100), "food", LocalDate.of(2026, 8, 11), null, "hdfc"))
            val result = executor().execute(EditTransactionAction.NAME, edit, ActionContext(Channel.MANUAL, locked = true))
            assertTrue(result is PennyResult.Err)
            assertTrue(edited.isEmpty())
        }

    @Test fun aManualEditRewritesThatTransaction() =
        runTest {
            val edit = TxnEdit(Money(100), "food", LocalDate.of(2026, 8, 11), "lunch", "hdfc")
            assertEquals(PennyResult.Ok(Unit), executor().run<Unit>(EditTransactionAction.NAME, EditTransactionInput("t1", edit)))
            assertEquals(listOf("t1" to edit), edited)
        }

    @Test fun aSpokenLogGoesToReviewAndSavesNothing() =
        runTest {
            val proposed = mutableListOf<Any?>()
            val sink =
                ReviewSink { _, input, _ ->
                    proposed += input
                    PennyResult.Ok(Unit)
                }
            val result = executor(sink).execute(LogTransactionAction.NAME, draft, ActionContext(Channel.VOICE, locked = false))
            assertEquals<PennyResult<Any?>>(PennyResult.Ok(Proposed), result)
            assertEquals(listOf<Any?>(draft), proposed)
            assertTrue(saved.isEmpty())
        }
}
