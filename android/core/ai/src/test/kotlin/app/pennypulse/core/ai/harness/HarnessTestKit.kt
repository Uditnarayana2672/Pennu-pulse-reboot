package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Test doubles shared by the harness tests (P13 part E7). */
class MutableClock(var now: Instant = Instant.parse("2026-11-22T06:30:00Z")) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this

    override fun instant(): Instant = now

    fun advance(d: Duration) {
        now = now.plus(d)
    }
}

/** The review form's batches in memory: rows land here and nothing is ever saved (only the user's Save does that). */
class FakeDesk : ProposalDesk {
    val batches = linkedMapOf<String, ProposalBatch>()
    val proposed = mutableListOf<Pair<String?, List<Proposal>>>()
    private var n = 0

    override suspend fun propose(
        transcript: String,
        rows: List<Proposal>,
        intoBatch: String?,
    ): List<String> {
        proposed += intoBatch to rows
        val open = intoBatch?.let { batches[it] }?.takeIf { it.status == BatchStatus.OPEN }
        if (open != null && open.proposals.size + rows.size <= MAX) {
            batches[open.id] = open.copy(proposals = open.proposals + rows)
            return listOf(open.id)
        }
        val id = "b${++n}"
        batches[id] = ProposalBatch(id, ProposalOrigin.NL_TEXT, BatchStatus.OPEN, transcript, Instant.EPOCH, rows)
        return listOf(id)
    }

    override suspend fun batch(batchId: String): ProposalBatch? = batches[batchId]

    override suspend fun update(
        batchId: String,
        row: Proposal,
    ) {
        val b = batches.getValue(batchId)
        batches[batchId] = b.copy(proposals = b.proposals.map { if (it.id == row.id) row else it })
    }

    override suspend fun remove(
        batchId: String,
        rowId: String,
    ) {
        val b = batches.getValue(batchId)
        batches[batchId] = b.copy(proposals = b.proposals.filter { it.id != rowId })
    }

    fun rows(batchId: String = "b1"): List<Proposal.Log> = batches.getValue(batchId).logs

    private companion object {
        const val MAX = 15
    }
}

/** The model, scripted: each call gets the prepared input and returns what [next] says. Records every call and its request id. */
class ScriptedModel : UnderstanderFactory {
    val calls = mutableListOf<CloudCall>()
    val inputs = mutableListOf<PreparedInput>()
    var next: (PreparedInput) -> PennyResult<Understanding> = { PennyResult.Ok(Understanding(emptyList(), "fake")) }
    var onCall: suspend (CloudCall) -> Unit = {}

    override fun forQuestion(call: CloudCall): Understander =
        Understander { input ->
            calls += call
            inputs += input
            onCall(call)
            next(input)
        }

    fun fail(stop: Stop) {
        onCall = { it.sink.stopped(stop) }
        next = { PennyResult.Err(PennyError.Unavailable(retryable = true)) }
    }
}

class RecordingAnswerer : QuestionAnswerer {
    val asked = mutableListOf<QuestionTask>()

    override suspend fun answer(
        task: QuestionTask,
        trace: RunTrace,
    ): Map<String, String> {
        asked += task
        trace.emit(HarnessEvent.Replied("answer to ${task.question.workflowId}"))
        return mapOf("period" to "this")
    }
}

object Fixture {
    val today: LocalDate = LocalDate.parse("2026-11-22")
    val transport = CategoryOption("c-transport", "Transport", income = false)
    val food = CategoryOption("c-food", "Food", income = false)
    val salary = CategoryOption("c-salary", "Salary", income = true)
    val old = CategoryOption("c-old", "Petrol", income = false, archived = true)
    val hdfc = AccountOption("acc-hdfc", "HDFC", isDefault = false)
    val cash = AccountOption("acc-cash", "Cash", isDefault = true)

    fun context() =
        HarnessContext {
            ContextSnapshot(
                language = app.pennypulse.domain.ai.Language.EN,
                today = today,
                categories = listOf(transport, food, salary, old),
                accounts = listOf(hdfc, cash),
            )
        }

    val allowAll = FeatureGate { GateDecision.Allowed }

    fun ids(): app.pennypulse.domain.repo.IdGenerator {
        var n = 0
        return app.pennypulse.domain.repo.IdGenerator { "row-${++n}" }
    }
}

/** Word index of [text] in the prepared message (first match). */
fun PreparedInput.at(text: String): Int = words.indexOfFirst { it.text.equals(text, ignoreCase = true) }.also { require(it >= 0) { "no word $text" } }

/** Amount candidate id written at word [text]. */
fun PreparedInput.amountAt(text: String): String = amounts.first { at(text) in it.words }.id
