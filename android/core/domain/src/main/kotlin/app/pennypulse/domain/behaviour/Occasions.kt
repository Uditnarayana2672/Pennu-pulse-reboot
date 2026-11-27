package app.pennypulse.domain.behaviour

import app.pennypulse.domain.money.Money
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A spike day in one category (LLD 23 §5.6): the entries that made it, and the category's usual (median) spending day. */
data class Occasion(val categoryId: String?, val date: LocalDate, val entries: List<SpendEntry>, val dayTotal: Money, val usualDay: Money) {
    val amount: Money get() = Money(entries.sumOf { it.amount.minor })
    val keys: Set<String> get() = entries.map { NoteKey.of(it.note) }.filter(String::isNotEmpty).toSet()
}

/** Two or more categories each above their usual day within a few days: reported with dates and amounts, never named. */
data class SpendCluster(val from: LocalDate, val to: LocalDate, val categoryIds: List<String?>, val aboveUsual: Money, val entries: List<SpendEntry>)

object OccasionFinder {
    /**
     * Spike days over the whole slice (3 periods and the current one), committed spending left out. A day is a spike when its total
     * is above both [OccasionRules.spikeFactor] × the category's median spending day and the percentile of its other days, or when it
     * holds an entry above the factor × the category's median entry. Each day is compared with the others, never with itself.
     */
    fun find(entries: List<SpendEntry>, rules: OccasionRules): List<Occasion> =
        entries.groupBy { it.categoryId }.flatMap { (categoryId, list) -> spikes(categoryId, list, rules) }.sortedBy { it.date }

    private fun spikes(categoryId: String?, entries: List<SpendEntry>, rules: OccasionRules): List<Occasion> {
        if (entries.size < rules.minCategoryEntries) return emptyList()
        val days = entries.groupBy { it.date }
        if (days.size < 2) return emptyList()
        return days.mapNotNull { (date, list) ->
            val total = list.sumOf { it.amount.minor }
            val otherDays = days.filterKeys { it != date }.values.map { d -> d.sumOf { it.amount.minor } }.sorted()
            val usual = median(otherDays)
            val others = entries.filter { it.date != date }.map { it.amount.minor }.sorted()
            val big = list.filter { it.amount.minor > median(others) * rules.spikeFactor }
            val daySpike = total > usual * rules.spikeFactor && total > percentile(otherDays, rules.spikePercentile)
            when {
                big.isNotEmpty() -> Occasion(categoryId, date, big, Money(total), Money(usual))
                daySpike -> Occasion(categoryId, date, list, Money(total), Money(usual))
                else -> null
            }
        }
    }

    /** Clusters in [window]: elevated days within [OccasionRules.clusterDays] of the first one, from at least two categories. */
    fun clusters(all: List<SpendEntry>, window: FrameWindow, rules: OccasionRules): List<SpendCluster> {
        val elevated = all.groupBy { it.categoryId }.flatMap { (categoryId, list) ->
            if (list.size < rules.minCategoryEntries) return@flatMap emptyList()
            val days = list.groupBy { it.date }
            days.filterKeys { it in window }.mapNotNull { (date, entries) ->
                val total = entries.sumOf { it.amount.minor }
                val usual = median(days.filterKeys { it != date }.values.map { d -> d.sumOf { it.amount.minor } }.sorted())
                Elevated(date, categoryId, total - usual, entries).takeIf { usual > 0 && total * 100 > usual * rules.clusterElevatedPct }
            }
        }.sortedBy { it.date }
        val clusters = mutableListOf<SpendCluster>()
        var rest = elevated
        while (rest.isNotEmpty()) {
            val first = rest.first().date
            val (group, after) = rest.partition { ChronoUnit.DAYS.between(first, it.date) < rules.clusterDays }
            rest = after
            if (group.map { it.categoryId }.distinct().size < 2) continue
            clusters += SpendCluster(
                first,
                group.maxOf { it.date },
                group.map { it.categoryId }.distinct(),
                Money(group.sumOf { it.excess }),
                group.flatMap { it.entries },
            )
        }
        return clusters
    }

    private data class Elevated(val date: LocalDate, val categoryId: String?, val excess: Long, val entries: List<SpendEntry>)

    internal fun median(sorted: List<Long>): Long = when {
        sorted.isEmpty() -> 0
        sorted.size % 2 == 1 -> sorted[sorted.size / 2]
        else -> (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
    }

    /** Nearest-rank percentile of an ascending list. */
    private fun percentile(sorted: List<Long>, pct: Int): Long =
        if (sorted.isEmpty()) 0 else sorted[((pct * sorted.size + 99) / 100 - 1).coerceIn(0, sorted.size - 1)]
}
