package app.pennypulse.core.ai.prepare

import app.pennypulse.core.ai.privacy.Numbers
import app.pennypulse.domain.ai.Tense
import app.pennypulse.domain.ai.Word
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * Date and time candidates (LLD 21 §4, D3). "kal" and "parso" mean the past or the future by the message's tense (FC-143): past verbs
 * give yesterday, future verbs tomorrow, and with no verb both are offered so the model (or an ask-back) decides. Weekdays mean the
 * most recent one (today included) unless the message is about the future. Today comes from the caller's injected clock.
 */
object DateNormaliser {
    data class FoundDate(val value: LocalDate, val words: IntRange, val tense: Tense)

    data class FoundTime(val value: LocalTime, val words: IntRange)

    private val TODAY = setOf("aaj", "aj", "today", "tonight", "आज")
    private val KAL = setOf("kal", "kl", "कल")
    private val PARSO = setOf("parso", "parson", "parsoon", "परसों", "परसो")
    private val YESTERDAY = setOf("yesterday")
    private val TOMORROW = setOf("tomorrow", "tmrw", "tmr")
    private val LAST = setOf("last", "pichle", "pichhle", "pichla", "पिछले", "पिछला")
    private val NEXT = setOf("next", "agle", "agla", "अगले", "अगला")

    private val PAST = setOf(
        "gaya", "gaye", "gayi", "gai", "liya", "liye", "li", "diya", "diye", "di", "lage", "laga", "lagi", "kiya", "kiye", "tha", "the",
        "thi", "mila", "mile", "mili", "aaya", "aayi", "aaye", "aya", "ayi", "aye", "hua", "hue", "hui", "nikle", "nikla", "nikale",
        "bhara", "bhare", "chukaya", "paid", "spent", "bought", "gave", "got", "took", "was", "were", "had", "came", "went", "ate",
        "गए", "गया", "गई", "गयी", "दिए", "दिया", "दी", "लिया", "लिए", "ली", "लगे", "लगा", "लगी", "था", "थे", "थी", "किया", "किए",
        "मिला", "मिले", "आया", "आई", "आए", "हुआ", "हुए", "हुई", "भरा", "भरे",
    )
    private val FUTURE = setOf(
        "dena", "dene", "denge", "dunga", "dungi", "doonga", "karunga", "karungi", "karna", "karenge", "jaana", "jana", "lena",
        "lunga", "lungi", "bharna", "chukana", "will", "shall", "gonna", "plan", "planning",
        "देना", "देने", "देंगे", "दूंगा", "दूंगी", "करूंगा", "करना", "करेंगे", "जाना", "लेना", "लूंगा", "भरना",
    )

    private val WEEKDAYS: Map<String, DayOfWeek> = buildMap {
        fun add(day: DayOfWeek, vararg names: String) = names.forEach { put(NumberWords.key(it), day) }
        add(DayOfWeek.MONDAY, "monday", "mon", "somvaar", "somvar", "somwar", "सोमवार")
        add(DayOfWeek.TUESDAY, "tuesday", "tue", "tues", "mangalvaar", "mangalvar", "mangalwar", "मंगलवार")
        add(DayOfWeek.WEDNESDAY, "wednesday", "wed", "budhvaar", "budhvar", "budhwar", "बुधवार")
        add(DayOfWeek.THURSDAY, "thursday", "thu", "thur", "thurs", "guruvaar", "guruvar", "guruwar", "brihaspativar", "गुरुवार", "बृहस्पतिवार")
        add(DayOfWeek.FRIDAY, "friday", "fri", "shukravaar", "shukravar", "shukrawar", "शुक्रवार")
        add(DayOfWeek.SATURDAY, "saturday", "shanivaar", "shanivar", "shaniwar", "शनिवार")
        add(DayOfWeek.SUNDAY, "sunday", "ravivaar", "ravivar", "raviwar", "itwaar", "itvaar", "इतवार", "रविवार")
    }

    private val ED_PAST = Regex("""^[a-z]{3,}ed$""")

    /** The message's tense from its verbs: more past cues gives PAST, more future cues FUTURE, a tie or none UNKNOWN. */
    fun tense(words: List<Word>): Tense {
        val keys = words.map { NumberWords.key(it.text) }
        val past = keys.count { it in PAST || ED_PAST.matches(it) }
        val future = keys.count { it in FUTURE }
        return when {
            past > future -> Tense.PAST
            future > past -> Tense.FUTURE
            else -> Tense.UNKNOWN
        }
    }

    fun dates(
        words: List<Word>,
        today: LocalDate,
    ): List<FoundDate> {
        val keys = words.map { NumberWords.key(it.text) }
        val tense = tense(words)
        val out = mutableListOf<FoundDate>()
        var i = 0
        while (i < keys.size) {
            val k = keys[i]
            when {
                k == "day" && keys.getOrNull(i + 1) == "before" && keys.getOrNull(i + 2) == "yesterday" -> {
                    out += FoundDate(today.minusDays(2), i..i + 2, Tense.PAST)
                    i += 2
                }
                k == "day" && keys.getOrNull(i + 1) == "after" && keys.getOrNull(i + 2) == "tomorrow" -> {
                    out += FoundDate(today.plusDays(2), i..i + 2, Tense.FUTURE)
                    i += 2
                }
                k in TODAY -> out += FoundDate(today, i..i, tense)
                k in YESTERDAY -> out += FoundDate(today.minusDays(1), i..i, Tense.PAST)
                k in TOMORROW -> out += FoundDate(today.plusDays(1), i..i, Tense.FUTURE)
                k in KAL -> out += either(today, 1, i, tense)
                k in PARSO -> out += either(today, 2, i, tense)
                k in WEEKDAYS -> out += weekday(WEEKDAYS.getValue(k), today, keys.getOrNull(i - 1), i, tense)
            }
            i++
        }
        return out
    }

    private fun either(
        today: LocalDate,
        days: Long,
        i: Int,
        tense: Tense,
    ): List<FoundDate> =
        when (tense) {
            Tense.PAST -> listOf(FoundDate(today.minusDays(days), i..i, Tense.PAST))
            Tense.FUTURE -> listOf(FoundDate(today.plusDays(days), i..i, Tense.FUTURE))
            Tense.UNKNOWN -> listOf(FoundDate(today.minusDays(days), i..i, Tense.UNKNOWN), FoundDate(today.plusDays(days), i..i, Tense.UNKNOWN))
        }

    private fun weekday(
        day: DayOfWeek,
        today: LocalDate,
        before: String?,
        i: Int,
        tense: Tense,
    ): FoundDate {
        val start = if (before in LAST || before in NEXT) i - 1 else i
        val date = when {
            before in NEXT || (tense == Tense.FUTURE && before !in LAST) -> today.with(TemporalAdjusters.next(day))
            before in LAST -> today.with(TemporalAdjusters.previous(day))
            else -> today.with(TemporalAdjusters.previousOrSame(day))
        }
        return FoundDate(date, start..i, if (date.isAfter(today)) Tense.FUTURE else Tense.PAST)
    }

    // ------------------------------------------------------------------ times (reminders, quiet hours by chat)

    private val CLOCK = Regex("""^(\d{1,2})(?::(\d{2}))?(am|pm)?$""")
    private val BAJE = setOf("baje", "bje", "बजे", "o'clock", "oclock")
    private val NIGHT = setOf("raat", "rat", "रात", "shaam", "sham", "शाम", "evening", "night")
    private val NOON = setOf("dopahar", "dopehar", "दोपहर", "afternoon")
    private val MORNING = setOf("subah", "subha", "सुबह", "morning")
    private const val HALF_DAY = 12
    private const val AFTERNOON_LAST = 5

    fun times(words: List<Word>): List<FoundTime> {
        val keys = words.map { NumberWords.key(Numbers.asciiDigits(it.text)) }
        return keys.indices.mapNotNull { timeAt(keys, it) }
    }

    /** "9 pm", "9pm", "21:00", "raat 9 baje", "subah 8 baje" starting at word [i]; null when it is not a time. */
    private fun timeAt(
        keys: List<String>,
        i: Int,
    ): FoundTime? {
        val m = CLOCK.matchEntire(keys[i]) ?: return null
        val next = keys.getOrNull(i + 1)
        val ampm = m.groupValues[3].ifEmpty { if (next == "am" || next == "pm") next else "" }
        val baje = next in BAJE
        if (ampm.isEmpty() && m.groupValues[2].isEmpty() && !baje) return null
        val before = keys.getOrNull(i - 1)
        val hour = hourOf(m.groupValues[1].toInt(), ampm, before)
        val minute = m.groupValues[2].ifEmpty { "0" }.toInt()
        if (hour !in 0..23 || minute !in 0..59) return null
        val first = if (before in NIGHT || before in NOON || before in MORNING) i - 1 else i
        val last = if (baje || (m.groupValues[3].isEmpty() && ampm.isNotEmpty())) i + 1 else i
        return FoundTime(LocalTime.of(hour, minute), first..last)
    }

    private fun hourOf(
        hour: Int,
        ampm: String,
        before: String?,
    ): Int =
        when {
            ampm == "pm" && hour < HALF_DAY -> hour + HALF_DAY
            ampm == "am" && hour == HALF_DAY -> 0
            ampm.isNotEmpty() -> hour
            before in NIGHT && hour < HALF_DAY -> hour + HALF_DAY
            before in NIGHT && hour == HALF_DAY -> 0
            before in NOON && hour <= AFTERNOON_LAST -> hour + HALF_DAY
            else -> hour
        }
}
