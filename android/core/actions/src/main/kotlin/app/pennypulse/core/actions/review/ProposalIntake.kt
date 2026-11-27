package app.pennypulse.core.actions.review

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ReviewSink
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.TransactionDraft
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.review.ProposalValidator
import java.time.Clock
import java.time.Instant

/**
 * Where proposals come in (LLD 07): validates them and stores them as open batches. It is the executor's [ReviewSink], so a write
 * from voice, chat, SMS or the agent lands here instead of in Records (PP-D15).
 */
class ProposalIntake(private val store: ProposalStore, private val validator: ProposalValidator, private val ids: IdGenerator, private val clock: Clock) :
    ReviewSink {
    /** Stores [proposals] as one or more open batches of at most [ProposalValidator.MAX_ROWS] rows (FC-47). Returns the batch ids. */
    suspend fun propose(
        origin: ProposalOrigin,
        transcript: String?,
        proposals: List<Proposal>,
    ): List<String> {
        if (proposals.isEmpty()) return emptyList()
        val checked = validator.validate(proposals)
        return checked.chunked(ProposalValidator.MAX_ROWS).map { rows ->
            val batch = ProposalBatch(ids.newId(), origin, BatchStatus.OPEN, transcript, Instant.now(clock), rows)
            store.insert(batch)
            batch.id
        }
    }

    /**
     * R9 (LLD 21 §19): new rows join the open batch [batchId] while it has room (at most [ProposalValidator.MAX_ROWS] rows); the rest,
     * or all of them when that batch is no longer open, go into new batches. Returns the batch ids that received rows.
     */
    suspend fun append(
        batchId: String?,
        origin: ProposalOrigin,
        transcript: String?,
        proposals: List<Proposal>,
    ): List<String> {
        if (proposals.isEmpty()) return emptyList()
        val open = batchId?.let { store.get(it) }?.takeIf { it.status == BatchStatus.OPEN } ?: return propose(origin, transcript, proposals)
        val room = (ProposalValidator.MAX_ROWS - open.proposals.size).coerceAtLeast(0)
        val now = proposals.take(room)
        if (now.isNotEmpty()) store.replaceProposals(open.id, validator.validate(open.proposals + now))
        return listOfNotNull(open.id.takeIf { now.isNotEmpty() }) + propose(origin, transcript, proposals.drop(room))
    }

    /** Only `log_transaction` can be proposed so far; the rows carry any action name for later steps (FC-51). */
    override suspend fun propose(
        name: ActionName,
        input: Any?,
        ctx: ActionContext,
    ): PennyResult<Unit> {
        val draft = input as? TransactionDraft
        if (name != LogTransactionAction.NAME || draft == null || draft.mode == AddMode.TRANSFER) {
            return PennyResult.Err(PennyError.NotAllowed(NOT_REVIEWABLE))
        }
        val origin = originOf(ctx.channel) ?: return PennyResult.Err(PennyError.NotAllowed(NOT_REVIEWABLE))
        val entry = Proposal.Log(
            draft.id, draft.mode, draft.amount, draft.categoryId, draft.accountId, draft.date, draft.note, time = draft.time, daypart = draft.daypart,
        )
        propose(origin, null, listOf(entry))
        return PennyResult.Ok(Unit)
    }

    companion object {
        const val NOT_REVIEWABLE = "not_reviewable"

        fun originOf(channel: Channel): ProposalOrigin? =
            when (channel) {
                Channel.VOICE -> ProposalOrigin.VOICE
                Channel.CHAT -> ProposalOrigin.NL_TEXT
                Channel.SMS -> ProposalOrigin.SMS
                Channel.IMPORT -> ProposalOrigin.CAS
                Channel.AGENT -> ProposalOrigin.AGENT
                Channel.MANUAL, Channel.WIDGET -> null
            }

        fun channelOf(origin: ProposalOrigin): Channel =
            when (origin) {
                ProposalOrigin.VOICE -> Channel.VOICE
                ProposalOrigin.NL_TEXT -> Channel.CHAT
                ProposalOrigin.SMS -> Channel.SMS
                ProposalOrigin.CAS -> Channel.IMPORT
                ProposalOrigin.AGENT -> Channel.AGENT
            }
    }
}
