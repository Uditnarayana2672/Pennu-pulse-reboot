package app.pennypulse.core.ai.context

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.analysis.GetSpendingAction
import app.pennypulse.core.actions.analysis.SpendingQuery
import app.pennypulse.core.actions.analysis.SpendingReport
import app.pennypulse.core.actions.budget.SetBudgetAction
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerHistory
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.ReviewReason
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class MoneySnapshotTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private var at = Instant.parse("2026-11-24T18:15:00Z")
    private val clock = object : Clock() {
        override fun getZone(): ZoneId = this@MoneySnapshotTest.zone

        override fun withZone(zone: ZoneId): Clock = Clock.fixed(at, zone)

        override fun instant(): Instant = at
    }
    private val initial = PeriodSpan("period-a", LocalDate.parse("2026-10-25"), LocalDate.parse("2026-11-24"))
    private val next = PeriodSpan("period-b", initial.endsOn.plusDays(1), LocalDate.parse("2026-12-24"))
    private val spans = mutableListOf(initial)
    private var locked = false
    private var spent = Money(123_456)
    private var reads = 0
    private var prepares = 0
    private var update: suspend (Money) -> Unit = { spent = it }
    private val actions = SetActionCatalog(
        setOf(
            action(GetSpendingAction.NAME, ActionKind.READ) {
                val input = it as SpendingQuery
                reads++
                PennyResult.Ok(SpendingReport(input.category, spent))
            },
            action(LogTransactionAction.NAME, ActionKind.WRITE) { mutation(it) },
            action(EditTransactionAction.NAME, ActionKind.WRITE) { mutation(it) },
            action(DeleteTransactionAction.NAME, ActionKind.DESTRUCTIVE) { mutation(it) },
            action(SetBudgetAction.NAME, ActionKind.WRITE) { PennyResult.Ok(Unit) },
        ),
    )
    private val executor = ActionExecutor(actions, PolicyEngine { GateDecision.Allowed }) { _, _, _ -> PennyResult.Ok(Unit) }
    private val ledger = object : LedgerReader {
        override suspend fun history() = LedgerHistory(spans.toList(), initial.startsOn)

        override suspend fun entries(from: LocalDate, to: LocalDate) = emptyList<LedgerEntry>()

        override suspend fun entry(id: String): LedgerEntry? = null
    }
    private val periods = object : PeriodNavigator {
        override suspend fun prepareCurrent(): String {
            prepares++
            spans.add(next)
            return next.id
        }

        override suspend fun previousPeriodId(fromId: String): String? = null

        override suspend fun nextPeriodId(fromId: String): String? = null
    }
    private val review = object : ReviewMarks {
        override fun observe() = flowOf(mapOf("r" to ReviewReason.CATEGORY_GUESSED))

        override suspend fun mark(txnId: String, reason: ReviewReason) = error("Unexpected write")

        override suspend fun clear(txnId: String) = error("Unexpected write")
    }
    private val snapshots = MoneySnapshot(executor, ledger, periods, review, clock) { locked }

    @Test fun savedEditedDeletedAndSetupActionsInvalidateWhileReadsAndUnconfirmedWritesDoNot() = runTest {
        val first = current()
        assertEquals(1, first.toReview)
        assertSame(first, current())
        val query = SpendingQuery(initial.id)
        assertEquals(SpendingReport(null, spent), first.read(GetSpendingAction.NAME, query))
        assertEquals(1, reads)
        executor.run<SpendingReport>(GetSpendingAction.NAME, query)
        assertSame(first, current())
        executor.execute(LogTransactionAction.NAME, Money.ZERO, ActionContext(Channel.CHAT, locked = false))
        assertSame(first, current())

        executor.execute(LogTransactionAction.NAME, Money(88_101), ActionContext.MANUAL)
        assertEquals(Money(88_101), current().spending?.spent)
        executor.execute(EditTransactionAction.NAME, Money(19_227), ActionContext.MANUAL)
        assertEquals(Money(19_227), current().spending?.spent)
        executor.execute(DeleteTransactionAction.NAME, Money.ZERO, ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog))
        assertEquals(Money.ZERO, current().spending?.spent)
        val beforeSetup = reads
        executor.execute(SetBudgetAction.NAME, Unit, ActionContext.MANUAL)
        current()
        assertEquals(beforeSetup + 1, reads)
    }

    @Test fun lockAndLocalPeriodRolloverChangeWhatCanBeRead() = runTest {
        locked = true
        assertEquals(PennyResult.Err(PennyError.Locked), snapshots.current())
        assertEquals(0, reads)
        locked = false
        assertEquals(initial, current().period)
        at = at.plusSeconds(3600)
        val rolled = current()
        assertEquals(next, rolled.period)
        assertEquals(1, rolled.completePeriods)
        assertEquals(1, prepares)
    }

    @Test fun anInFlightWriteCannotPublishAStaleSnapshot() = runTest {
        current()
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        update = { money ->
            started.complete(Unit)
            finish.await()
            spent = money
        }
        val writing = launch { executor.execute(LogTransactionAction.NAME, Money(64_381), ActionContext.MANUAL) }
        started.await()
        assertIs<PennyResult.Err>(snapshots.current())
        finish.complete(Unit)
        writing.join()
        assertEquals(Money(64_381), current().spending?.spent)
    }

    private suspend fun current() = assertIs<PennyResult.Ok<SnapshotFacts>>(snapshots.current()).value

    private suspend fun mutation(value: Any?): PennyResult<Unit> {
        update(value as Money)
        return PennyResult.Ok(Unit)
    }

    private fun action(
        name: ActionName,
        kind: ActionKind,
        run: suspend (Any?) -> PennyResult<Any>,
    ): Action<Any?, Any> = object : Action<Any?, Any> {
        override val spec = ActionSpec(name, kind, FeatureKey.READS_BASIC, false, emptyList())

        override suspend fun run(input: Any?, ctx: ActionContext) = run(input)
    }
}
