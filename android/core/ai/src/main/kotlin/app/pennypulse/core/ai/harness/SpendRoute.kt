package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.playbook.SpendReply
import app.pennypulse.core.ai.prepare.ParsedSpend
import app.pennypulse.domain.behaviour.SpendAsk

/**
 * Which questions the new playbook answers (LLD 23 SB14, §8.2). The old overspending files go to `diagnose_spending` on phones
 * that can run it (older phones keep the v1 files). A simpler workflow keeps its question unless the words ask for something only
 * the engine does: exclusions, a place in a ranking, the day behind a total, why, habits or where the period is heading.
 */
object SpendRoute {
    /** Replaced outright by `diagnose_spending` (§0 SB14). */
    private val REPLACED = setOf("overspend_why", "budget_tight")

    /** Simple reads whose deeper form is the engine's. */
    private val DEEPER = setOf("spend_in_period", "biggest_spends", "where_money_went", "weekday_weekend", "budget_status_category")

    private val ENGINE_ONLY = setOf(
        SpendAsk.PEAK_DAY,
        SpendAsk.OVERRUN,
        SpendAsk.WHY,
        SpendAsk.PATTERNS,
        SpendAsk.OCCASION_COST,
        SpendAsk.FORECAST,
        SpendAsk.WHAT_IF,
    )

    fun diagnose(workflowId: String?, parsed: ParsedSpend?): Boolean = when (workflowId) {
        SpendReply.PLAYBOOK -> true
        in REPLACED -> true
        // No workflow was picked: only a question code reads with confidence; anything else stays with the open loop.
        null -> parsed?.confident == true
        in DEEPER -> parsed != null && parsed.confident && needsEngine(parsed)
        else -> false
    }

    private fun needsEngine(parsed: ParsedSpend): Boolean =
        !parsed.frame.exclusions.isEmpty || parsed.frame.rank > 1 || parsed.frame.asks.any { it in ENGINE_ONLY }
}
