package app.pennypulse.core.ai.harness

import app.pennypulse.domain.behaviour.LinkRequest
import app.pennypulse.domain.behaviour.LinkedMoney
import app.pennypulse.domain.behaviour.TxnLinkStore
import app.pennypulse.domain.result.PennyResult
import kotlinx.coroutines.flow.MutableStateFlow

/** Confirmed money back in memory; [made] turns a request into the link the real store would return. */
class FakeLinks(private val made: (LinkRequest) -> LinkedMoney) : TxnLinkStore {
    val data = MutableStateFlow(emptyList<LinkedMoney>())

    override fun observe() = data

    override suspend fun load() = data.value

    override suspend fun confirm(request: LinkRequest): PennyResult<Unit> {
        data.value = data.value + made(request)
        return PennyResult.Ok(Unit)
    }

    override suspend fun remove(fromId: String, toId: String) {
        data.value = data.value.filterNot { it.back.id == fromId && it.spent.id == toId }
    }
}
