package app.pennypulse.core.ai.afford

import app.pennypulse.core.actions.affordability.AffordQuery
import app.pennypulse.core.actions.affordability.AffordRunner
import app.pennypulse.core.ai.playbook.AffordReply
import app.pennypulse.core.ai.tools.AffordLocal
import app.pennypulse.domain.affordability.AffordRequest
import app.pennypulse.domain.affordability.Method
import app.pennypulse.domain.affordability.Mode
import app.pennypulse.domain.affordability.Status
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate

/** What the silent check says: the verdict, the way to pay, and one line a screen can show as it is (LLD 24 AF16). */
data class SilentVerdict(val status: Status, val method: Method?, val earliestFullDate: LocalDate?, val line: String)

/**
 * The silent mode of the engine (LLD 24 AF16), for the future checkout warning: `evaluate(request, mode = SILENT)` gives the verdict and one
 * line. It never asks (the planner returns the report for SILENT, so a fact that was not asked is assumed on the safe side and listed), never
 * calls the cloud, and shows nothing by itself: the caller decides where the line goes. No UI is built in this part.
 */
class AffordSilent(private val runner: AffordRunner, private val reply: AffordReply) {
    suspend fun check(
        request: AffordRequest,
        language: Language,
    ): SilentVerdict? {
        val answer = (runner.answer(AffordQuery(request.copy(mode = Mode.SILENT))) as? PennyResult.Ok)?.value ?: return null
        val line = reply.parts(AffordLocal(answer, answer.report), language)?.verdict ?: return null
        return SilentVerdict(answer.decision.status, answer.decision.chosen?.method, answer.decision.earliestFullDate, line)
    }
}
