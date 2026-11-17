package app.pennypulse.rules

import app.pennypulse.domain.rules.AmountStat

/**
 * Median and median absolute deviation, weighted so that recent entries count more (LLD 06 §3, FC-39). Whole numbers only:
 * a weight halves every [HALF_LIFE_DAYS] days and falls linearly in between, which is close to a true exponential and needs no
 * floating point next to money (CLAUDE.md rule 2).
 */
object RobustStats {
    const val HALF_LIFE_DAYS = 90L
    private const val SCALE = 1L shl 40
    private const val MAX_HALVINGS = 39L

    fun weight(ageDays: Long): Long {
        val age = ageDays.coerceAtLeast(0)
        val halvings = age / HALF_LIFE_DAYS
        if (halvings > MAX_HALVINGS) return 1
        val base = SCALE shr halvings.toInt()
        return (base - base * (age % HALF_LIFE_DAYS) / (2 * HALF_LIFE_DAYS)).coerceAtLeast(1)
    }

    /** [samples] are (amount, weight). Null when empty. [AmountStat.count] is the plain number of entries. */
    fun summarize(samples: List<Pair<Long, Long>>): AmountStat? {
        if (samples.isEmpty()) return null
        val median = weightedMedian(samples)
        val spread = weightedMedian(samples.map { (amount, w) -> Math.abs(amount - median) to w })
        return AmountStat(median, spread, samples.size)
    }

    /** The lower weighted median: the smallest value at which at least half of the total weight is reached. */
    fun weightedMedian(samples: List<Pair<Long, Long>>): Long {
        val sorted = samples.sortedBy { it.first }
        val total = sorted.sumOf { it.second }
        var running = 0L
        for ((value, w) in sorted) {
            running += w
            if (running * 2 >= total) return value
        }
        return sorted.last().first
    }
}
