package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.BudgetDate
import app.pennypulse.domain.ai.DateRangeCandidate
import app.pennypulse.domain.ai.Word
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.DateTimeParseException
import java.time.temporal.TemporalAdjusters

/** Additive candidates for the ledger. Existing single-date and amount ids keep their fast-path meanings. */
internal object DateRanges {
    fun find(words: List<Word>, today: LocalDate): List<DateRangeCandidate> {
        val tokens = words.map { word ->
            word.text.lowercase().map { c -> c.digitToIntOrNull()?.digitToChar() ?: c }.joinToString("")
        }
        val results = mutableListOf<DateRangeCandidate>()
        var start = 0
        while (start < tokens.size) {
            val match = (minOf(tokens.size, start + MAX_WORDS) downTo start + 1).firstNotNullOfOrNull { end ->
                val ambiguousMonth = end == start + 1 && tokens[start] in AMBIGUOUS_MONTHS
                if (ambiguousMonth && tokens.getOrNull(start - 1) !in MONTH_CUES) {
                    null
                } else {
                    parse(tokens.subList(start, end).joinToString(" "), today)?.copy(words = start until end)
                }
            }
            if (match == null) {
                start++
            } else {
                results += match.copy(id = "r${results.size + 1}")
                start = match.words.last + 1
            }
        }
        return results
    }

    private fun parse(text: String, today: LocalDate): DateRangeCandidate? {
        relative(text, today)?.let { return it }
        val weekday = WEEKDAY.matchEntire(text)
        if (weekday != null) {
            val pattern = weekday.groupValues[1]
            val days = when (pattern) {
                "weekend", "weekends" -> DayOfWeek.entries.drop(5)
                "weekdays" -> DayOfWeek.entries.take(5)
                else -> listOf(DayOfWeek.valueOf(pattern.removeSuffix("s").uppercase()))
            }.toSet()
            val label = weekday.groupValues[2]
            val range = if (label.isEmpty()) candidate() else monthRange(label, today) ?: return null
            return range.copy(weekdays = days)
        }
        return try {
            calendar(text, today)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun relative(text: String, today: LocalDate): DateRangeCandidate? {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return when (text) {
            "this period", "this budget period", "this month", "is mahine", "इस महीने" -> candidate().copy(period = BudgetDate.THIS)
            "last period", "previous period", "last budget period", "last month", "pichle mahine", "पिछले महीने" ->
                candidate().copy(period = BudgetDate.LAST)
            "this week", "is hafte", "इस हफ्ते" -> candidate(monday, monday.plusDays(6))
            "last week", "previous week", "pichle hafte", "पिछले हफ्ते" -> candidate(monday.minusWeeks(1), monday.minusDays(1))
            "past week" -> candidate(today.minusDays(6), today)
            else -> {
                val match = RELATIVE.matchEntire(text) ?: return null
                val hasPrefix = match.groupValues[1].isNotEmpty()
                val hasAgo = match.groupValues[4].isNotEmpty()
                if (hasPrefix == hasAgo || (hasAgo && match.groupValues[3] == "months")) return null
                val count = match.groupValues[2].toLongOrNull()?.takeIf { it in 1..MAX_DAYS } ?: return null
                when {
                    match.groupValues[3] == "months" -> candidate(today.minusMonths(count).plusDays(1), today)
                    match.groupValues[1].isEmpty() -> today.minusDays(count).let { candidate(it, it) }
                    else -> candidate(today.minusDays(count - 1), today)
                }
            }
        }
    }

    private fun calendar(text: String, today: LocalDate): DateRangeCandidate? {
        val dates = text.removePrefix("from ").removePrefix("between ").split(RANGE_SEPARATOR, limit = 2)
        if (dates.size == 2) {
            val end = day(dates[1], today) ?: return null
            val start = day(dates[0], today) ?: dates[0].dayNumber()?.let { validDate(YearMonth.from(end), it) } ?: return null
            return if (start <= end) candidate(start, end) else null
        }
        day(text, today)?.let { return candidate(it, it) }
        return monthRange(text, today)
    }

    private fun day(text: String, anchor: LocalDate): LocalDate? {
        if (ISO.matches(text)) return LocalDate.parse(text)
        val numeric = NUMERIC.matchEntire(text)
        if (numeric != null) {
            val (d, m, y) = numeric.destructured
            val month = Month.of(m.toInt().takeIf { it in 1..12 } ?: return null)
            return resolveDay(month, y, d.toInt(), anchor)
        }
        val named = NAMED.matchEntire(text)
        if (named != null) {
            val (d, m, y) = named.destructured
            val month = MONTHS[m] ?: return null
            return resolveDay(month, y, d.toInt(), anchor)
        }
        val ordinal = ORDINAL.matchEntire(text) ?: return null
        val month = YearMonth.from(anchor)
        val date = validDate(month, ordinal.groupValues[1].toInt()) ?: return null
        return if (date > anchor) validDate(month.minusMonths(1), date.dayOfMonth) else date
    }

    private fun monthRange(text: String, today: LocalDate): DateRangeCandidate? {
        val (m, y) = MONTH_ONLY.matchEntire(text)?.destructured ?: return null
        val month = MONTHS[m] ?: return null
        val resolved = resolveMonth(month, y, today)
        return candidate(resolved.atDay(1), resolved.atEndOfMonth())
    }

    private fun resolveDay(month: Month, year: String, day: Int, anchor: LocalDate): LocalDate? {
        val resolved = resolveMonth(month, year, anchor)
        val date = validDate(resolved, day) ?: return null
        return if (year.isEmpty() && date > anchor) validDate(resolved.minusYears(1), day) else date
    }

    private fun resolveMonth(month: Month, year: String, today: LocalDate): YearMonth {
        val inferred = if (month > today.month) today.year - 1 else today.year
        return YearMonth.of(year.toIntOrNull() ?: inferred, month)
    }

    private fun validDate(month: YearMonth, day: Int): LocalDate? = day.takeIf { it in 1..month.lengthOfMonth() }?.let(month::atDay)

    private fun String.dayNumber(): Int? = removeSuffix("st").removeSuffix("nd").removeSuffix("rd").removeSuffix("th").toIntOrNull()

    private fun candidate(from: LocalDate? = null, to: LocalDate? = null) = DateRangeCandidate("", IntRange.EMPTY, from, to)

    private const val MAX_WORDS = 9
    private const val MAX_DAYS = 3660L
    private val ISO = Regex("""[0-9]{4}-[0-9]{2}-[0-9]{2}""")
    private val NUMERIC = Regex("""([0-9]{1,2})/([0-9]{1,2})(?:/([0-9]{4}))?""")
    private val NAMED = Regex("""([0-9]{1,2})(?:st|nd|rd|th)? ([\p{L}\p{M}]+)(?: ([0-9]{4}))?""")
    private val MONTH_ONLY = Regex("""([\p{L}\p{M}]+)(?: ([0-9]{4}))?""")
    private val ORDINAL = Regex("""([0-9]{1,2})(?:st|nd|rd|th)""")
    private val RELATIVE = Regex("""(?:(last|past) )?([0-9]{1,4}) (day|days|months)( ago)?""")
    private val RANGE_SEPARATOR = Regex(""" (?:to|through|until|and|से) |[–—]""")
    private val WEEKDAY = Regex("""(mondays|tuesdays|wednesdays|thursdays|fridays|saturdays|sundays|weekends?|weekdays)(?: in (.+))?""")
    private val AMBIGUOUS_MONTHS = setOf("may", "march", "august")
    private val MONTH_CUES = setOf("in", "during", "for", "since")
    private val MONTHS = Month.entries.flatMap { month ->
        val name = month.name.lowercase()
        listOf(name to month, name.take(3) to month)
    }.toMap() + ("sept" to Month.SEPTEMBER) +
        listOf("जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्टूबर", "नवंबर", "दिसंबर")
            .withIndex().associate { (i, name) -> name to Month.of(i + 1) } +
        mapOf("फरवरी" to Month.FEBRUARY, "सितम्बर" to Month.SEPTEMBER, "अक्तूबर" to Month.OCTOBER, "नवम्बर" to Month.NOVEMBER, "दिसम्बर" to Month.DECEMBER)
}
