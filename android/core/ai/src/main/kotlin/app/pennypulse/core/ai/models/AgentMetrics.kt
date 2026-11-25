package app.pennypulse.core.ai.models

/** Process-local diagnostic counters. Only the internal application installs a sink. */
object AgentMetrics {
    @Volatile var sink: ((String, Int) -> Unit)? = null

    fun record(event: String, count: Int = 1) {
        sink?.invoke(event, count)
    }

    // Keep only totals for recent opaque request IDs. The sink receives numbers and fixed event names.
    private val costs = object : LinkedHashMap<String, Int>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?) = size > 64
    }

    @Synchronized fun cloudAnswered(requestId: String, inputChars: Int, outputChars: Int) {
        val log = sink ?: return
        val cost = cloudCost(inputChars, outputChars)
        val total = cost + (costs[requestId] ?: 0)
        costs[requestId] = total
        log("estimated_cost_microusd", cost)
        log("question_estimated_cost_microusd", total)
    }

    // Reference cost for comparing replays, in micro-USD, at $1/$5 per million estimated input/output tokens.
    // The relay does not return a provider invoice or its hidden prompt size.
    fun cloudCost(inputChars: Int, outputChars: Int) =
        (inputChars + 3) / 4 + 5 * ((outputChars + 3) / 4)
}
