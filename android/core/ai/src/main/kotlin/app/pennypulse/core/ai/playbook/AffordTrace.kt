package app.pennypulse.core.ai.playbook

import app.pennypulse.core.ai.tools.AffordLocal
import app.pennypulse.domain.affordability.NeedKind
import app.pennypulse.domain.affordability.StressScenario
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The trace lines of an affordability answer (LLD 24 §15), written on the phone from what the engine did. They say how much was checked
 * and what was skipped, never an amount: "Your balances and income stayed on this phone" is the summary the chat adds.
 */
object AffordTrace {
    data class Line(val tool: String, val text: String)

    private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    fun lines(local: AffordLocal): List<Line> {
        val a = local.answer
        val state = a.state
        val d = a.decision
        val fixed = state.commitments.size
        val out = mutableListOf<Line>()
        out +=
            Line("afford.facts", "Checked balances, salary, $fixed fixed ${if (fixed == 1) "cost" else "costs"}, ${monthsOf(state.dataDepthDays)} of spending")
        out += asked(local)
        val low = a.pack.binding
        val lastPayment = d.options.flatMap { o -> o.payments.map { it.date } }.maxOrNull() ?: state.today
        out +=
            Line(
                "afford.engine",
                "Looked ${monthsAhead(lastPayment.toEpochDay(), state.today.toEpochDay())} ahead" +
                    (low?.let { " · lowest point ${DAY.format(it.date)}" } ?: ""),
            )
        val ways = d.options.count { it.method != app.pennypulse.domain.affordability.Method.EMI_ENVELOPE }
        out += Line("afford.options", "Compared $ways ${if (ways == 1) "way" else "ways"} to pay")
        d.chosen?.stress?.let { s ->
            val name = when (s.scenario) {
                StressScenario.SALARY_LATE -> "Late-salary check"
                StressScenario.ESSENTIALS_UP -> "Dearer-essentials check"
                StressScenario.RATE_UP -> "Rate-rise check"
                null -> "Stress check"
            }
            out += Line("afford.stress", "$name: ${if (s.passed) "holds" else "tight${s.worstDate?.let { " on ${DAY.format(it)}" }.orEmpty()}"}")
        }
        return out
    }

    private fun asked(local: AffordLocal): Line {
        val needs = local.answer.decision.needs
        val skipped = local.answer.state.assumptions.any { it.code == app.pennypulse.domain.affordability.AssumptionCode.VOI_SKIPPED }
        return when {
            needs.any { it.kind == NeedKind.CONFIRM_BALANCE } -> Line("afford.asked", "Worth confirming your balance")
            skipped -> Line("afford.asked", "Didn't ask about your balance: it wouldn't change the answer")
            else -> Line("afford.asked", "Nothing to confirm")
        }
    }

    private fun monthsOf(days: Int): String {
        val months = (days + 15) / 30
        return if (months <= 1) "1 month" else "$months months"
    }

    private fun monthsAhead(
        end: Long,
        start: Long,
    ): String {
        val months = ((end - start + 15) / 30).coerceAtLeast(3L)
        return "$months months"
    }
}
