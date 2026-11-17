package app.pennypulse.core.data

import app.pennypulse.core.data.budget.ClosedPeriodException
import app.pennypulse.core.database.dao.RuleViolationException
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlinx.coroutines.CancellationException

/**
 * Where data-layer exceptions become [PennyError]s (LLD 03 §3, S1-C5): ports return results, never throw.
 * Known rule exceptions keep their meaning as a key; anything else is [PennyError.Unexpected] with its class name only,
 * so nothing about the user's data travels with it.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun <T> adapterEdge(block: suspend () -> T): PennyResult<T> =
    try {
        PennyResult.Ok(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (expected: ClosedPeriodException) {
        PennyResult.Err(PennyError.Conflict(CLOSED_PERIOD))
    } catch (e: RuleViolationException) {
        PennyResult.Err(PennyError.Conflict(e.code.name))
    } catch (e: Exception) {
        PennyResult.Err(PennyError.Unexpected(e::class.simpleName ?: "unknown"))
    }

const val CLOSED_PERIOD = "closed_period"
