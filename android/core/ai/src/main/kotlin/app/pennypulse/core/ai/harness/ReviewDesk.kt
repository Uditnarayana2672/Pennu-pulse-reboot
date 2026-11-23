package app.pennypulse.core.ai.harness

import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalBatch
import app.pennypulse.domain.review.ProposalOrigin
import kotlinx.coroutines.flow.first

/**
 * [ProposalDesk] over the review service (LLD 07): chat rows are `nl_text` proposals, validated on the way in and on every change.
 * The voice harness (P14 E) gives [origin] = VOICE, so the review form shows its batches over the page.
 */
class ReviewDesk(private val intake: ProposalIntake, private val service: ProposalService, private val origin: ProposalOrigin = ProposalOrigin.NL_TEXT) :
    ProposalDesk {
    override suspend fun propose(
        transcript: String,
        rows: List<Proposal>,
        intoBatch: String?,
    ): List<String> = intake.append(intoBatch, origin, transcript, rows)

    override suspend fun batch(batchId: String): ProposalBatch? = service.observe(batchId).first()

    override suspend fun update(
        batchId: String,
        row: Proposal,
    ) {
        service.edit(batchId, row)
    }

    override suspend fun remove(
        batchId: String,
        rowId: String,
    ) {
        service.remove(batchId, rowId)
    }
}
