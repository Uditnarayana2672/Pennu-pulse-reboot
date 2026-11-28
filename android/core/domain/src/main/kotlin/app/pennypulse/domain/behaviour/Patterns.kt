package app.pennypulse.domain.behaviour

import java.time.LocalDate

/**
 * What the detectors share, built once per analysis: occasions, routines, which times are usable, and the discovery window's
 * coverage. Every entry has exactly one nature (S11-C6): committed, else occasion, else routine, else ordinary.
 */
class Patterns(
    val time: TimeUse,
    val occasions: List<Occasion>,
    val routines: List<Routine>,
    val bursts: List<Burst>,
    val discovery: WindowCoverage,
    private val profile: BehaviourProfile?,
) {
    private val occasionIds = occasions.flatMapTo(HashSet()) { o -> o.entries.map { it.id } }

    fun natureOf(entry: SpendEntry): SpendNature = when {
        profile?.natureOf(entry) == SpendNature.COMMITTED -> SpendNature.COMMITTED
        entry.id in occasionIds -> SpendNature.OCCASION
        routines.any { it.matches(entry) } -> SpendNature.ROUTINE
        else -> SpendNature.ORDINARY
    }

    companion object {
        /** Routines are discovered in the 28 days ending [asOf]; with too little observed there are none (SB8, P6). */
        fun build(slice: LedgerSlice, profile: BehaviourProfile?, asOf: LocalDate, today: LocalDate, rules: BehaviourRules): Patterns {
            val time = TimeUse(slice.entries + slice.incoming)
            val open = slice.counted.filter { profile?.natureOf(it) != SpendNature.COMMITTED }
            val occasions = OccasionFinder.find(open, rules.occasion)
            val occasionIds = occasions.flatMapTo(HashSet()) { o -> o.entries.map { it.id } }
            val from = asOf.minusDays(rules.routine.windowDays - 1L)
            val first = slice.counted.minOfOrNull { it.date }
            val start = if (first != null && first > from) first else from
            val coverage = Coverage.window(slice, start, asOf, today, rules.coverage)
            val statuses = Coverage.statuses(slice, start, asOf, today, rules.coverage)
            val candidates = open.filter { it.date in start..asOf && it.id !in occasionIds }
            val found = if (coverage.thin(rules.coverage)) {
                RoutineResult(emptyList(), emptyList())
            } else {
                RoutineFinder(rules.routine, time, statuses).find(candidates)
            }
            val routines = found.routines.map { r -> slice.choices.label(r.signature)?.let { r.copy(label = it) } ?: r }
            return Patterns(time, occasions, routines, found.bursts, coverage, profile)
        }
    }
}
