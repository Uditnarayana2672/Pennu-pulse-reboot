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
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.ReviewAccount
import app.pennypulse.domain.review.ReviewCategory
import app.pennypulse.domain.review.ReviewFacts
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.flowOf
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

    private class Marks : ReviewMarks {
        val marked = mutableMapOf<String, ReviewReason>()

        override fun observe() = flowOf(marked.toMap())

        override suspend fun mark(txnId: String, reason: ReviewReason) {
            marked[txnId] = reason
        }

        override suspend fun clear(txnId: String) = Unit
    }

    private fun review(marks: Marks): SaveReview {
        val facts = object : ReviewFacts {
            override suspend fun categories() = emptyList<ReviewCategory>()

            override suspend fun accounts() = emptyList<ReviewAccount>()

            override suspend fun similarSince(amount: Money, categoryId: String?, since: LocalDate) =
                saved.any { it.amount == amount && it.categoryId == categoryId && (it.date ?: TODAY) >= since }

            override suspend fun categoryUse(categoryId: String, on: LocalDate) = null
        }
        val writes = object : AtomicWrites {
            override suspend fun <T> run(block: suspend () -> PennyResult<T>) = block()
        }
        return SaveReview(facts, marks, writes, Clock.fixed(Instant.parse("2026-12-22T06:00:00Z"), ZoneOffset.UTC))
    }

    @Test fun aSecondEntryLikeOneSavedTodayGoesToReview() = runTest {
        val marks = Marks()
        val log = LogTransactionAction(writer, review(marks))
        log.run(draft, ActionContext.MANUAL)
        assertTrue(marks.marked.isEmpty())
        log.run(draft.copy(id = "d2", note = "again"), ActionContext.MANUAL)
        log.run(draft.copy(id = "d3", categoryId = "rent"), ActionContext.MANUAL)
        log.run(draft.copy(id = "d4", amount = Money(1_000)), ActionContext.MANUAL)
        assertEquals(mapOf("d2" to ReviewReason.POSSIBLE_DUPLICATE), marks.marked)
    }

    @Test fun theSameThingYesterdayIsNormalAndAGuessedCategoryIsReviewed() = runTest {
        val marks = Marks()
        val log = LogTransactionAction(writer, review(marks))
        log.run(draft.copy(date = TODAY.minusDays(1)), ActionContext.MANUAL)
        log.run(draft.copy(id = "d2"), ActionContext.MANUAL)
        assertTrue(marks.marked.isEmpty())
        log.run(draft.copy(id = "d3", amount = Money(5_000), categoryGuessed = true), ActionContext.MANUAL)
        assertEquals(mapOf("d3" to ReviewReason.CATEGORY_GUESSED), marks.marked)
    }

    private companion object {
        val TODAY: LocalDate = LocalDate.of(2026, 12, 22)
    }
}
