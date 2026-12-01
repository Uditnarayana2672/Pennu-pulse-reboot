package app.pennypulse.domain.format

import java.time.LocalDate

/** Fixed English labels so output is identical on every device and in tests (no Locale involved). */
object DateLabels {
    private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val weekdays = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    /** "10 Aug". */
    fun dayMonth(d: LocalDate) = "${d.dayOfMonth} ${months[d.monthValue - 1]}"

    /** "10 Aug 2027". */
    fun dayMonthYear(d: LocalDate) = "${dayMonth(d)} ${d.year}"

    /** "Mar 2028". */
    fun monthYear(m: java.time.YearMonth) = "${months[m.monthValue - 1]} ${m.year}"

    /** "Tue 11 Aug". */
    fun weekdayDayMonth(d: LocalDate) = "${weekdays[d.dayOfWeek.value - 1]} ${dayMonth(d)}"

    /** The period label: "<day> <month> – <day> <month>". */
    fun range(start: LocalDate, end: LocalDate) = "${dayMonth(start)} – ${dayMonth(end)}"
}
