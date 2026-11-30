package app.pennypulse.domain.behaviour

import app.pennypulse.domain.money.Money
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

/** What a routine is grouped by, most specific first (LLD 23 §5.3). It is also all a routine may be called. */
sealed interface RoutineKey {
    data class Words(val note: String) : RoutineKey

    data class Part(val daypart: Daypart) : RoutineKey

    /** No words and no time: similar amounts. */
    data object Amounts : RoutineKey
}

/** A learned time window: [center] in minutes of the day, and the observed range of its members. */
data class TimeWindow(val center: Int, val earliest: LocalTime, val latest: LocalTime)

/** The days a habit can fall on: only these count as observed, as matched and as still to come. */
enum class DayType {
    WEEKDAYS,
    WEEKENDS,
    ANY,
    ;

    fun includes(date: LocalDate): Boolean = when (this) {
        WEEKDAYS -> !date.isWeekend()
        WEEKENDS -> date.isWeekend()
        ANY -> true
    }
}

/**
 * A repeating habit in the 28-day discovery window (LLD 23 §5.3). [matches] says whether any entry (an older one too, for the
 * baseline) belongs to it. [observedHalves] are the comparable days observed, bracketed days counting one half.
 */
data class Routine(
    val categoryId: String?,
    val key: RoutineKey,
    val amounts: LongRange,
    val window: TimeWindow?,
    val dayType: DayType,
    val members: List<SpendEntry>,
    val observedHalves: Int,
    val typical: Money,
    val dormant: Boolean,
    private val halfWindow: Int,
    private val time: TimeUse,
    /** The name the user confirmed for it (LLD 23 §4.2). */
    val label: String? = null,
) {
    /** What it is called in sentences: the user's confirmed name, else what it is keyed by. */
    val shownAs: RoutineKey get() = label?.let(RoutineKey::Words) ?: key
    val signature: String get() = PatternSignature.of(this).value

    val matchedDays: Int get() = members.map { it.date }.distinct().size

    /** Comparable observed days, rounded up from halves, never fewer than the days it matched. */
    val observedDays: Int get() = maxOf((observedHalves + 1) / 2, matchedDays)
    val timedCount: Int get() = if (window == null) 0 else members.count { time.clock(it) != null }
    val everyDay: Boolean get() = matchedDays >= observedDays

    fun matches(entry: SpendEntry): Boolean {
        if (entry.categoryId != categoryId || entry.amount.minor !in amounts) return false
        val keyed = when (key) {
            is RoutineKey.Words -> NoteKey.of(entry.note) == key.note
            is RoutineKey.Part -> NoteKey.of(entry.note).isEmpty() && time.daypart(entry) == key.daypart
            RoutineKey.Amounts -> NoteKey.of(entry.note).isEmpty() && time.daypart(entry) == null
        }
        if (!keyed) return false
        val clock = window?.let { time.clock(entry) } ?: return true
        return Clocks.distance(Clocks.minutes(clock), window.center) <= halfWindow
    }
}

/** A few payments packed into a few days (or three days): described, never called a habit or forecast. */
data class Burst(val categoryId: String?, val key: RoutineKey, val entries: List<SpendEntry>)

data class RoutineResult(val routines: List<Routine>, val bursts: List<Burst>)

/** Circular minute-of-day arithmetic, so 23:50 and 00:10 are twenty minutes apart. */
internal object Clocks {
    const val DAY = 24 * 60

    fun minutes(time: LocalTime) = time.hour * 60 + time.minute

    fun time(minutes: Int): LocalTime = LocalTime.of(Math.floorMod(minutes, DAY) / 60, Math.floorMod(minutes, DAY) % 60)

    fun distance(a: Int, b: Int): Int {
        val d = Math.floorMod(a - b, DAY)
        return minOf(d, DAY - d)
    }

    /** Signed offset of [minute] from [from], in -720..719. */
    fun offset(minute: Int, from: Int): Int = Math.floorMod(minute - from + DAY / 2, DAY) - DAY / 2
}

/** The routine detector (SB7). Candidates are the discovery window's entries that are neither committed nor part of an occasion. */
class RoutineFinder(private val rules: RoutineRules, private val time: TimeUse, private val statuses: Map<LocalDate, DayStatus>) {
    fun find(candidates: List<SpendEntry>): RoutineResult {
        val routines = mutableListOf<Routine>()
        val bursts = mutableListOf<Burst>()
        for ((categoryId, entries) in candidates.groupBy { it.categoryId }) {
            for ((key, group) in keyGroups(entries)) {
                val found = routinesOf(categoryId, key, group)
                routines += found
                if (found.isEmpty()) burst(categoryId, key, group)?.let(bursts::add)
            }
        }
        return RoutineResult(
            routines.sortedWith(compareByDescending<Routine> { it.members.sumOf { e -> e.amount.minor } }.thenBy { it.typical }),
            bursts.sortedByDescending { it.entries.sumOf { e -> e.amount.minor } },
        )
    }

    /** Words first; without words the part of the day; without either, bands of similar amounts. */
    private fun keyGroups(entries: List<SpendEntry>): List<Pair<RoutineKey, List<SpendEntry>>> {
        val worded = entries.filter { NoteKey.of(it.note).isNotEmpty() }
        val unworded = entries - worded.toSet()
        val parted = unworded.filter { time.daypart(it) != null }
        val groups = mutableListOf<Pair<RoutineKey, List<SpendEntry>>>()
        worded.groupBy { NoteKey.of(it.note) }.forEach { (note, list) -> groups += RoutineKey.Words(note) to list }
        parted.groupBy { checkNotNull(time.daypart(it)) }.forEach { (part, list) -> groups += RoutineKey.Part(part) to list }
        amountBands(unworded - parted.toSet()).forEach { groups += RoutineKey.Amounts to it }
        return groups
    }

    private fun amountBands(entries: List<SpendEntry>): List<List<SpendEntry>> {
        var rest = entries.sortedBy { it.amount.minor }
        val bands = mutableListOf<List<SpendEntry>>()
        while (rest.isNotEmpty()) {
            val median = rest[rest.size / 2].amount.minor
            val (band, other) = rest.partition { Math.abs(it.amount.minor - median) * 100 <= median * rules.amountBandPct }
            bands += band
            rest = other
        }
        return bands
    }

    /** Time windows first (lunch and evening at one shop are two routines), then the amount split, then the qualifying rules. */
    private fun routinesOf(categoryId: String?, key: RoutineKey, group: List<SpendEntry>): List<Routine> {
        val result = mutableListOf<Routine>()
        var rest = group
        while (true) {
            val (window, members) = timeWindow(rest) ?: break
            result += splitByAmount(categoryId, key, members, window)
            rest = rest - members.toSet()
        }
        // Entries with a time outside every window are left for no routine; if no window exists, the whole key is one candidate.
        val untimed = if (result.isEmpty()) group else rest.filter { time.clock(it) == null }
        result += splitByAmount(categoryId, key, untimed, null)
        return result
    }

    /** The ±45-minute window covering the most distinct days, centred on its median and re-centred once. No chaining. */
    private fun timeWindow(entries: List<SpendEntry>): Pair<TimeWindow, List<SpendEntry>>? {
        val timed = entries.mapNotNull { e -> time.clock(e)?.let { e to Clocks.minutes(it) } }
        if (timed.map { it.first.date }.distinct().size < rules.timeMinDays) return null
        val width = rules.timeHalfWindowMin * 2
        val best = timed.map { it.second }.distinct().sorted().maxByOrNull { start ->
            timed.filter { Math.floorMod(it.second - start, Clocks.DAY) <= width }.map { it.first.date }.distinct().size
        } ?: return null
        var inside = timed.filter { Math.floorMod(it.second - best, Clocks.DAY) <= width }
        var center = best
        repeat(2) {
            val offsets = inside.map { Clocks.offset(it.second, center) }.sorted()
            center = Math.floorMod(center + offsets[offsets.size / 2], Clocks.DAY)
            inside = timed.filter { Clocks.distance(it.second, center) <= rules.timeHalfWindowMin }
            if (inside.isEmpty()) return null
        }
        if (inside.map { it.first.date }.distinct().size < rules.timeMinDays) return null
        val ordered = inside.sortedBy { Clocks.offset(it.second, center) }
        return TimeWindow(center, Clocks.time(ordered.first().second), Clocks.time(ordered.last().second)) to inside.map { it.first }
    }

    /** Two amount clusters whose medians differ by 2× or more, each on enough days, are the anchor and the small routine. */
    private fun splitByAmount(categoryId: String?, key: RoutineKey, entries: List<SpendEntry>, window: TimeWindow?): List<Routine> {
        val sorted = entries.sortedBy { it.amount.minor }
        val split = (1 until sorted.size).mapNotNull { cut ->
            val low = sorted.subList(0, cut)
            val high = sorted.subList(cut, sorted.size)
            val lowMedian = median(low)
            val highMedian = median(high)
            val enough = days(low) >= rules.bimodalMinDays && days(high) >= rules.bimodalMinDays
            if (enough && highMedian >= lowMedian * rules.bimodalRatio && high.first().amount > low.last().amount) {
                Triple(cut, highMedian - lowMedian, high.first().amount.minor - low.last().amount.minor)
            } else {
                null
            }
        }.maxByOrNull { it.third }
        if (split == null) return listOfNotNull(routine(categoryId, key, entries, 0..Long.MAX_VALUE, window))
        val boundary = (sorted[split.first - 1].amount.minor + sorted[split.first].amount.minor) / 2
        return listOfNotNull(
            routine(categoryId, key, sorted.subList(0, split.first), 0..boundary, window),
            routine(categoryId, key, sorted.subList(split.first, sorted.size), (boundary + 1)..Long.MAX_VALUE, window),
        )
    }

    private fun routine(categoryId: String?, key: RoutineKey, entries: List<SpendEntry>, amounts: LongRange, window: TimeWindow?): Routine? {
        if (!qualifies(entries)) return null
        val range = if (key == RoutineKey.Amounts) bandOf(entries, amounts) else amounts
        val dayType = dayType(entries)
        val members = entries.filter { dayType.includes(it.date) }
        val comparable = statuses.filter { dayType.includes(it.key) }
        val halves = comparable.values.sumOf { status ->
            when {
                !status.observed -> 0
                status == DayStatus.BRACKETED -> 1
                else -> 2
            }
        }
        return Routine(
            categoryId, key, range, window, dayType, entries.sortedBy { it.date }, halves, Money(median(members.ifEmpty { entries })),
            dormant(entries, comparable), rules.timeHalfWindowMin, time,
        )
    }

    /**
     * Weekdays or weekends when nearly all of it fell on them, and the other days either never had it or were observed enough to show
     * that it rarely does.
     */
    private fun dayType(entries: List<SpendEntry>): DayType = listOf(DayType.WEEKDAYS, DayType.WEEKENDS).firstOrNull { type ->
        val outside = entries.count { !type.includes(it.date) }
        val outsideObserved = statuses.count { !type.includes(it.key) && it.value.observed }
        (entries.size - outside) * 100 >= entries.size * rules.weekdaySharePct && (outside == 0 || outsideObserved >= rules.minWeekendObserved)
    } ?: DayType.ANY

    private fun bandOf(entries: List<SpendEntry>, within: LongRange): LongRange {
        val median = median(entries)
        val half = median * rules.amountBandPct / 100
        return maxOf(median - half, within.first)..minOf(median + half, within.last)
    }

    /** §5.3: at least [RoutineRules.minDays] distinct days, a span of 7 days or more, across 2 calendar weeks, and not one burst. */
    private fun qualifies(entries: List<SpendEntry>): Boolean {
        val dates = entries.map { it.date }.distinct().sorted()
        if (dates.size < rules.minDays) return false
        val span = ChronoUnit.DAYS.between(dates.first(), dates.last()) + 1
        val weeks = dates.map { it.get(IsoFields.WEEK_BASED_YEAR) * 100 + it.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR) }.distinct().size
        return span >= rules.minSpanDays && weeks >= rules.minWeeks
    }

    private fun burst(categoryId: String?, key: RoutineKey, entries: List<SpendEntry>): Burst? {
        val dates = entries.map { it.date }.distinct().sorted()
        val span = ChronoUnit.DAYS.between(dates.first(), dates.last()) + 1
        val packed = entries.size >= rules.burstMinEntries && span <= rules.burstMaxDays
        return if (packed || dates.size == rules.describeMinDays) Burst(categoryId, key, entries.sortedBy { it.date }) else null
    }

    /** No match in the latest two observed comparable weeks: kept as history, left out of forecasts (§5.3). */
    private fun dormant(entries: List<SpendEntry>, comparable: Map<LocalDate, DayStatus>): Boolean {
        fun week(d: LocalDate) = d.with(DayOfWeek.MONDAY)
        val latest = comparable.filter { it.value.observed }.keys.map(::week).distinct().sortedDescending().take(rules.dormantWeeks)
        return latest.size == rules.dormantWeeks && entries.none { week(it.date) in latest }
    }

    private fun days(entries: List<SpendEntry>) = entries.map { it.date }.distinct().size

    private fun median(entries: List<SpendEntry>) = OccasionFinder.median(entries.map { it.amount.minor }.sorted())
}
