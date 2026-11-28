package app.pennypulse.core.ai.memory

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.BudgetPaceReport
import app.pennypulse.core.actions.budget.CategoryPace
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.memory.AdviceEntry
import app.pennypulse.domain.memory.AdviceSource
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.memory.MemoryValue
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.getOrNull
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import java.time.Clock
import java.time.LocalDate

/**
 * The advice log (LLD 22 §11.4): what the user took of Penny's proposals, and, once that period is over, how it went. The outcome is
 * worked out by code from the budget, never by a model.
 */
class AdviceBook(
    private val store: MemoryStore,
    private val executor: ActionExecutor,
    private val ledger: LedgerReader,
    private val lock: AppLockState,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    /** The rows of a playbook's proposal that the user saved. [categories] names the ids. */
    suspend fun accepted(batch: ProposalBatch, playbookId: String, categories: Map<String, String>) {
        val today = LocalDate.now(clock)
        val current = ledger.history().periods.firstOrNull { today in it }?.id
        for (row in batch.proposals.filter { it.isComplete }) {
            val advice = advice(row, categories) ?: continue
            val periodId = advice.periodId ?: current
            store.addAdvice(
                AdviceEntry(ids.newId(), advice.text, advice.values, playbookId, AdviceSource.PROPOSAL, today, periodId, advice.categoryId),
            )
        }
    }

    private class Taken(val text: String, val values: Map<String, MemoryValue>, val periodId: String?, val categoryId: String?)

    /** Only budget advice has something code can judge later; other rows aren't advice. */
    private fun advice(row: Proposal, categories: Map<String, String>): Taken? = when (row) {
        is Proposal.SetLimit -> {
            val name = row.categoryId?.let(categories::get) ?: row.newCategoryName
            val amount = row.amount
            if (name == null || amount == null) {
                null
            } else {
                Taken(
                    "{C} limit set to {A}",
                    mapOf("C" to MemoryValue(text = name), "A" to MemoryValue(minor = amount.minor)),
                    row.periodId,
                    row.categoryId,
                )
            }
        }
        is Proposal.CopyBudgets -> Taken("Last period's budget copied", emptyMap(), row.periodId, null)
        else -> null
    }

    /** For advice whose period has ended and that has no outcome yet. */
    suspend fun addOutcomes() {
        if (lock.isLocked()) return
        val waiting = store.advice().filter { it.outcome == null && it.periodId != null }
        if (waiting.isEmpty()) return
        val today = LocalDate.now(clock)
        val ended = ledger.history().periods.filter { it.endsOn < today }.map { it.id }.toSet()
        for (entry in waiting.filter { it.periodId in ended }) {
            val report = executor.run<BudgetPaceReport>(BudgetPaceAction.NAME, checkNotNull(entry.periodId), ActionContext(Channel.AGENT, locked = false))
                .getOrNull() ?: continue
            store.setOutcome(entry.id, outcome(entry, report))
        }
    }

    private fun outcome(entry: AdviceEntry, report: BudgetPaceReport): String {
        val limited = report.categories.filter { it.status != BudgetStatus.NoLimit }
        val name = entry.values["C"]?.text
        if (name == null) return "${limited.count { it.status != BudgetStatus.Breached }} of ${limited.size} limits kept"
        val row = limited.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: return "no limit that period"
        return if (row.status == BudgetStatus.Breached) "limit passed${used(row)}" else "limit kept${used(row)}"
    }

    private fun used(row: CategoryPace): String = row.spentPct?.let { ": ${it.tenths / 10}% used" }.orEmpty()
}
