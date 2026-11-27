package app.pennypulse.domain.behaviour

import java.time.LocalTime

/**
 * Which entry times may be used for patterns (LLD 23 §4.1). A bank time, a time the user said and an alert arrival count. A save
 * time counts only weakly: never from a batch session (two or more entries saved together). No SMS data means no promptness
 * measure yet, so a single logging time counts.
 */
class TimeUse(entries: List<SpendEntry>) {
    private val batchSessions: Set<String> = entries.mapNotNull { it.loggingSessionId }.groupingBy { it }.eachCount()
        .filterValues { it > 1 }.keys

    fun inBatch(entry: SpendEntry): Boolean = entry.loggingSessionId in batchSessions

    fun clock(entry: SpendEntry): LocalTime? = when (entry.basis) {
        TimeBasis.SOURCE_EXACT, TimeBasis.USER_EXACT, TimeBasis.USER_APPROX, TimeBasis.ALERT_ARRIVAL -> entry.clock
        TimeBasis.LOGGING -> entry.clock.takeUnless { inBatch(entry) }
        TimeBasis.DAYPART, TimeBasis.UNKNOWN -> null
    }

    /** The user's part-of-day word, else the part of the day of a usable clock. */
    fun daypart(entry: SpendEntry): Daypart? = entry.daypart ?: clock(entry)?.let(Daypart::of)
}

/** The "who or what" of a manual entry (LLD 23 §4.2): the note in lower case, without amounts, dates or punctuation. */
object NoteKey {
    private val NOISE = Regex("""[\d\p{P}\p{S}]+""")
    private val SPACES = Regex("""\s+""")

    fun of(note: String?): String = note.orEmpty().lowercase().replace(NOISE, " ").replace(SPACES, " ").trim()
}
