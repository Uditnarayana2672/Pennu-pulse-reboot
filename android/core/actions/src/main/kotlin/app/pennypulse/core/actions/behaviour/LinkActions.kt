package app.pennypulse.core.actions.behaviour

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.domain.analysis.AnalysisView
import app.pennypulse.domain.analysis.NetAnalysis
import app.pennypulse.domain.behaviour.LinkRequest
import app.pennypulse.domain.behaviour.Recoveries
import app.pennypulse.domain.behaviour.TxnLinkStore
import app.pennypulse.domain.port.AnalysisReader
import app.pennypulse.domain.port.LedgerEntry
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/*
 * Money that came back for a payment (LLD 23 §4.4, §11.3). Neither write edits an entry. The two readers below are given only to chat's
 * own reads (Udit, 28 Nov: personal cost in chat only); every screen keeps reading what was recorded.
 */

private fun spec(name: ActionName) = ActionSpec(name, ActionKind.WRITE, FeatureKey.SCREENS_ALL, lockSafe = false, outputFields = emptyList())

/** `confirm_link`: the user said this money came back for that payment. */
class ConfirmLinkAction(private val store: TxnLinkStore) : Action<LinkRequest, Unit> {
    override val spec = spec(NAME)

    override suspend fun run(input: LinkRequest, ctx: ActionContext): PennyResult<Unit> = store.confirm(input)

    companion object {
        val NAME = ActionName("confirm_link")
    }
}

/** The pair a link joins. */
data class LinkPair(val fromId: String, val toId: String)

/** `remove_link`: "Money that came back" on the memory screen. Both entries stay; chat counts them as recorded again. */
class RemoveLinkAction(private val store: TxnLinkStore) : Action<LinkPair, Unit> {
    override val spec = spec(NAME)

    override suspend fun run(input: LinkPair, ctx: ActionContext): PennyResult<Unit> {
        store.remove(input.fromId, input.toId)
        return PennyResult.Ok(Unit)
    }

    companion object {
        val NAME = ActionName("remove_link")
    }
}

/** The ledger as chat reads it: payments at personal cost, and money that settled one is not income. */
class NetLedgerReader(private val recorded: LedgerReader, private val links: TxnLinkStore) : LedgerReader {
    override suspend fun history() = recorded.history()

    override suspend fun entries(from: LocalDate, to: LocalDate): List<LedgerEntry> = Recoveries.of(links.load()).net(recorded.entries(from, to))

    override suspend fun entry(id: String): LedgerEntry? = recorded.entry(id)?.let { Recoveries.of(links.load()).net(it) }
}

/** The period totals as chat says them. */
class NetAnalysisReader(private val recorded: AnalysisReader, private val links: TxnLinkStore) : AnalysisReader {
    override fun observe(periodId: String): Flow<AnalysisView?> = combine(recorded.observe(periodId), links.observe()) { view, list ->
        view?.copy(snapshot = NetAnalysis.of(view.snapshot, Recoveries.of(list)))
    }
}
