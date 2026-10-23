package app.pennypulse.domain.reminder

import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/** Arms (or, with null, cancels) the daily "log your expenses" reminder. Implemented on the platform side. */
fun interface ReminderScheduler {
    fun schedule(at: LocalTime?)
}

/** The daily reminder's maths: when it next fires, and whether quiet hours silence it. */
object ReminderPlanner {
    private val display = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    /** `profile.notify_time_local` is stored as HH:mm. */
    fun parse(text: String?): LocalTime? = text?.takeIf { it.isNotBlank() }?.let {
        try {
            LocalTime.parse(it)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    fun store(at: LocalTime): String = "%02d:%02d".format(at.hour, at.minute)

    fun label(at: LocalTime): String = display.format(at)

    /** The next moment at [at], strictly after [now]: today if it is still ahead, otherwise tomorrow (DST-safe via the zone). */
    fun next(now: ZonedDateTime, at: LocalTime): ZonedDateTime {
        val today = now.toLocalDate().atTime(at).atZone(now.zone)
        return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(at).atZone(now.zone)
    }

    /** Quiet hours run from [start] up to (not including) [end], and may wrap past midnight. Unset means never quiet. */
    fun inQuietHours(t: LocalTime, start: LocalTime?, end: LocalTime?): Boolean {
        if (start == null || end == null || start == end) return false
        return if (start < end) t >= start && t < end else t >= start || t < end
    }
}
