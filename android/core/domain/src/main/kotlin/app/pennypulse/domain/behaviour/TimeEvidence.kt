package app.pennypulse.domain.behaviour

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * How Penny knows when a payment happened (LLD 23 §4.1, SB5). The date is always known; the time is only as good as its basis.
 * [wire] is the `txn.time_basis` value.
 */
enum class TimeBasis(val wire: String) {
    /** The bank's own text gave the time. */
    SOURCE_EXACT("source_exact"),

    /** The user said or picked the time ("at 1:05", the time sheet). Authoritative: a later SMS never overwrites it. */
    USER_EXACT("user_exact"),

    /** "around 1", "just paid". */
    USER_APPROX("user_approx"),

    /** Only a part of the day from the user's words ("lunch", "raat ko"). Never a clock time. */
    DAYPART("daypart"),

    /** Saved on the day it happened with no time said: the save time. Usable only weakly (logging promptness, LLD 23 §4.1). */
    LOGGING("logging"),

    /** An SMS with no time in its text: when the alert arrived. */
    ALERT_ARRIVAL("alert_arrival"),

    /** No time at all. `occurred_at` then holds only a sort key (start of the day, or the save time for today). */
    UNKNOWN("unknown"),
    ;

    /** A clock time that may be shown and used for time patterns (logging only weakly, decided by the engine). */
    val hasClock: Boolean get() = this != DAYPART && this != UNKNOWN

    companion object {
        fun parse(wire: String?): TimeBasis = entries.firstOrNull { it.wire == wire } ?: UNKNOWN
    }
}

/** Parts of the day (LLD 23 §4.1). [wire] is the `txn.daypart` value. */
enum class Daypart(val wire: String) {
    MORNING("morning"),
    LUNCH("lunch"),
    AFTERNOON("afternoon"),
    EVENING("evening"),
    DINNER("dinner"),
    NIGHT("night"),
    ;

    companion object {
        fun parse(wire: String?): Daypart? = entries.firstOrNull { it.wire == wire }

        /** The part of the day a clock time falls in. "Dinner" comes only from words; a clock time at dinner hour is evening or night. */
        fun of(time: LocalTime): Daypart = when (time.hour) {
            in 5..10 -> MORNING
            in 11..14 -> LUNCH
            in 15..17 -> AFTERNOON
            in 18..20 -> EVENING
            else -> NIGHT
        }
    }
}

/** What the user said about the time, found on the phone by the normaliser or picked in the time sheet. */
sealed interface StatedTime {
    /** "at 1:05", or a time picked in the sheet. */
    data class Exact(val time: LocalTime) : StatedTime

    /** "around 1", "lagbhag 1 baje". */
    data class Approx(val time: LocalTime) : StatedTime

    /** "just paid", "abhi diye". */
    data object JustNow : StatedTime
}

/** What a bank SMS or notification parser hands over (LLD 12 boundary). No reader exists yet; this is its contract. */
data class SmsTiming(val bankDate: LocalDate?, val bankTime: LocalTime?, val arrival: Instant)

/** The time fields of one row, as stored. [occurredAt] is always set: when [basis] has no clock it is only a sort key. */
data class TimeEvidence(
    val occurredOn: LocalDate,
    val occurredAt: Instant,
    val basis: TimeBasis,
    val windowMin: Int?,
    val daypart: Daypart?,
    val sourceAt: Instant? = null,
)

/** A stored row's time as a screen shows it: [clock] is the time of day in the row's own zone, null when [basis] has none. */
data class StoredTime(val basis: TimeBasis, val clock: LocalTime?, val daypart: Daypart?) {
    companion object {
        val UNKNOWN = StoredTime(TimeBasis.UNKNOWN, null, null)
    }
}

/** A time edit (LLD 23 §4.1 "User edits the time"): keep what is there, set a time (authoritative), or say the time is unknown. */
sealed interface TimeChange {
    data object Keep : TimeChange

    data class Set(val time: LocalTime) : TimeChange

    data object Clear : TimeChange
}

/**
 * The §4.1 rules, one place for every capture path (keypad, voice, chat, review form, edit, SMS). Never invents a time: when none is
 * known, the basis is UNKNOWN (or DAYPART) and [TimeEvidence.occurredAt] is only a sort key, the start of the day for a past date or
 * the save time for today, so a derived balance (ADR-01) still counts an entry made today after this morning's anchor.
 */
object TimeEvidenceRules {
    const val EXACT_WINDOW = 1
    const val APPROX_WINDOW = 30
    const val JUST_NOW_WINDOW = 15
    const val DAYPART_WINDOW = 120
    const val ALERT_WINDOW = 15

    /** Entries saved within this many minutes of the previous one share a logging session (batch logging). */
    const val LOGGING_SESSION_MINUTES = 3L

    /**
     * A manual, voice or chat entry. [date] is the date the user chose (null = today), [stated] any time words, [daypart] any
     * part-of-day word. The user's words beat the save time; a past date without a time stays unknown.
     */
    fun forCapture(date: LocalDate?, stated: StatedTime?, daypart: Daypart?, now: Instant, zone: ZoneId): TimeEvidence {
        val today = now.atZone(zone).toLocalDate()
        val on = date ?: today
        return when (stated) {
            is StatedTime.Exact -> clock(on, stated.time, zone, TimeBasis.USER_EXACT, EXACT_WINDOW, daypart)
            is StatedTime.Approx -> clock(on, stated.time, zone, TimeBasis.USER_APPROX, APPROX_WINDOW, daypart)
            StatedTime.JustNow -> if (on == today) {
                TimeEvidence(on, now, TimeBasis.USER_APPROX, JUST_NOW_WINDOW, daypart ?: Daypart.of(now.atZone(zone).toLocalTime()))
            } else {
                noClock(on, today, now, zone, daypart)
            }
            null -> when {
                daypart != null -> noClock(on, today, now, zone, daypart)
                // The save time is not the user's word for the part of the day (a 9 pm batch), so no daypart from it.
                on == today -> TimeEvidence(on, now, TimeBasis.LOGGING, null, null)
                else -> noClock(on, today, now, zone, null)
            }
        }
    }

    /**
     * A bank SMS (LLD 23 §4.1, DS-17). The bank's date wins over arrival: "30 Nov" arriving at 00:03 on 1 Dec stays in November, with
     * no time. A time in the text is exact; no time on the day it arrived uses the arrival as an estimate.
     */
    fun forSms(sms: SmsTiming, zone: ZoneId): TimeEvidence {
        val arrived = sms.arrival.atZone(zone)
        val on = sms.bankDate ?: arrived.toLocalDate()
        return when {
            sms.bankTime != null -> clock(on, sms.bankTime, zone, TimeBasis.SOURCE_EXACT, EXACT_WINDOW, null).copy(sourceAt = sms.arrival)
            on == arrived.toLocalDate() -> TimeEvidence(
                on,
                sms.arrival,
                TimeBasis.ALERT_ARRIVAL,
                ALERT_WINDOW,
                Daypart.of(arrived.toLocalTime()),
                sourceAt = sms.arrival,
            )
            else -> TimeEvidence(on, startOf(on, zone), TimeBasis.UNKNOWN, null, null, sourceAt = sms.arrival)
        }
    }

    /**
     * An edit. [current] is the stored evidence (in the row's own zone [zone]). A set time is the user's and authoritative. A moved
     * date keeps a time the user or the bank gave; a logging time belonged to the old day, so it becomes unknown.
     */
    fun forEdit(current: TimeEvidence, newDate: LocalDate, change: TimeChange, now: Instant, zone: ZoneId): TimeEvidence {
        val today = now.atZone(zone).toLocalDate()
        return when (change) {
            is TimeChange.Set -> clock(newDate, change.time, zone, TimeBasis.USER_EXACT, EXACT_WINDOW, null)
            TimeChange.Clear -> noClock(newDate, today, now, zone, null)
            TimeChange.Keep -> when {
                newDate == current.occurredOn -> current
                current.basis in KEEPS_CLOCK_ON_MOVE -> {
                    val time = current.occurredAt.atZone(zone).toLocalTime()
                    clock(newDate, time, zone, current.basis, current.windowMin, current.daypart).copy(sourceAt = current.sourceAt)
                }
                current.basis == TimeBasis.DAYPART -> noClock(newDate, today, now, zone, current.daypart)
                else -> noClock(newDate, today, now, zone, null).copy(sourceAt = current.sourceAt)
            }
        }
    }

    private val KEEPS_CLOCK_ON_MOVE = setOf(TimeBasis.USER_EXACT, TimeBasis.USER_APPROX, TimeBasis.SOURCE_EXACT, TimeBasis.ALERT_ARRIVAL)

    private fun clock(on: LocalDate, time: LocalTime, zone: ZoneId, basis: TimeBasis, window: Int?, daypart: Daypart?) =
        TimeEvidence(on, on.atTime(time).atZone(zone).toInstant(), basis, window, daypart ?: Daypart.of(time))

    private fun noClock(on: LocalDate, today: LocalDate, now: Instant, zone: ZoneId, daypart: Daypart?) = TimeEvidence(
        on,
        if (on == today) now else startOf(on, zone),
        if (daypart != null) TimeBasis.DAYPART else TimeBasis.UNKNOWN,
        if (daypart != null) DAYPART_WINDOW else null,
        daypart,
    )

    private fun startOf(on: LocalDate, zone: ZoneId): Instant = on.atStartOfDay(zone).toInstant()
}
