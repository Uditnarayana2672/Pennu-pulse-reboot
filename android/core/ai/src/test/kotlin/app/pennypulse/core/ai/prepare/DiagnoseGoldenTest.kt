package app.pennypulse.core.ai.prepare

import app.pennypulse.core.ai.harness.SpendRoute
import app.pennypulse.core.ai.playbook.SpendReply
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.Comparison
import app.pennypulse.domain.behaviour.FramePeriod
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.RankBy
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendNature
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * P17 part F: the golden questions for `diagnose_spending` in the three wave-1 languages (LLD 23 §14, DS-26). A question passes
 * when it is routed to the playbook with the expected frame, or, marked `none`, when code doesn't claim it. The bar is 90% per
 * language, and no question that belongs elsewhere may ever be claimed.
 */
class DiagnoseGoldenTest {
    private val today = LocalDate.parse("2026-11-24")
    private val categories = listOf("Food", "EMI & Loans", "Rent & Housing", "Transport", "Shopping", "Groceries", "Salary").map {
        CategoryOption(id(it), it, income = it == "Salary")
    }

    private fun id(name: String) = name.substringBefore(' ').lowercase()

    private fun parse(text: String, language: Language) =
        FrameParser.parse(Preparer.prepare(PrepareRequest(text, language, today, categories)))

    private fun routed(text: String, language: Language) = parse(text, language)?.takeIf { it.confident }

    /** Null when the parsed frame is what [expected] says; else what differs. */
    private fun mismatch(text: String, expected: String, language: Language): String? {
        val parsed = routed(text, language)
        if (expected == "none") return if (parsed == null) null else "claimed as ${parsed.frame.asks}"
        val frame = parsed?.frame ?: return "not routed (${parse(text, language)?.frame?.asks})"
        val parts = expected.split(' ')
        val options = parts.drop(1).associate { it.substringBefore('=') to it.substringAfter('=', "") }
        val period = when (val p = options["period"]) {
            null -> FramePeriod.ThisPeriod
            "last" -> FramePeriod.LastPeriod
            "first20" -> FramePeriod.FirstDays(20)
            else -> LocalDate.parse(p.removePrefix("date:")).let { FramePeriod.Dates(it, it) }
        }
        val days = when (options["days"]) {
            "weekend" -> setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
            "weekday" -> DayOfWeek.entries.take(5).toSet()
            else -> emptySet()
        }
        fun list(key: String) = options[key]?.split(',')?.toSet().orEmpty()
        val comparison = when (options["cmp"]) {
            "usual" -> Comparison.USUAL
            "last" -> Comparison.LAST_PERIOD_SAME_ELAPSED
            "weekly" -> Comparison.WEEKLY
            else -> null
        }
        val wanted = listOf(
            "asks" to (parts.first().split(',').toSet() to frame.asks.map { it.name.lowercase() }.toSet()),
            "category" to (list("cat") to frame.categoryIds),
            "excluded" to (list("ex") to frame.exclusions.categoryIds),
            "fixed" to (("fixed" in options) to (SpendNature.COMMITTED in frame.exclusions.natures)),
            "period" to (period to frame.period),
            "days" to (days to frame.weekdays),
            "comparison" to (comparison to frame.comparison),
            "rank" to ((options["rank"]?.toInt() ?: 1) to frame.rank),
            "rankBy" to ((if (options["by"] == "overrun") RankBy.OVERRUN else RankBy.SPEND) to frame.rankBy),
        )
        val wrong = wanted.filter { it.second.first != it.second.second }
        return if (wrong.isEmpty()) null else wrong.joinToString { "${it.first}: wanted ${it.second.first}, got ${it.second.second}" }
    }

    private fun check(file: String, language: Language) {
        val cases = checkNotNull(javaClass.getResource("/golden/$file")).readText().lines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.substringBefore('|').trim() to it.substringAfter('|').trim() }
        assertTrue(cases.size >= 40, "$file has ${cases.size}")
        val failures = cases.mapNotNull { (text, expected) -> mismatch(text, expected, language)?.let { Triple(text, expected, it) } }
        val report = failures.joinToString("\n") { "$file: ${it.first} → ${it.third}" }
        println("GOLDEN $file: ${cases.size - failures.size}/${cases.size}\n$report")
        assertTrue((cases.size - failures.size) * 100 >= cases.size * 90, "below 90%:\n$report")
        // Claiming someone else's message is worse than missing one's own: never.
        assertEquals(emptyList(), failures.filter { it.second == "none" }, report)
    }

    @Test fun english() = check("diagnose-en.txt", Language.EN)

    @Test fun hinglish() = check("diagnose-hinglish.txt", Language.HINGLISH)

    @Test fun hindi() = check("diagnose-hi.txt", Language.HI)

    private fun resource(name: String) = checkNotNull(javaClass.getResource("/golden/$name")).readText().lines()
        .filter { it.isNotBlank() && !it.startsWith("#") }

    private fun language(code: String) = when (code) {
        "hi" -> Language.HI
        "hinglish" -> Language.HINGLISH
        else -> Language.EN
    }

    /** "That dinner" and "that one-off" point at what the last answer showed. */
    private val seen = listOf(SeenSpend("dinner with friends food डिनर", setOf("one-off")))

    private fun followUpWrong(frame: QuestionFrame, more: Boolean, expected: List<String>): List<String> = expected.filterNot { word ->
        val value = word.substringAfter('=', "")
        when (word.substringBefore('=')) {
            "more" -> more
            "weekend" -> frame.weekdays == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)
            "weekday" -> frame.weekdays == DayOfWeek.entries.take(5).toSet()
            "weekly" -> frame.comparison == Comparison.WEEKLY
            "forecast" -> SpendAsk.FORECAST in frame.asks && SpendAsk.WHAT_IF in frame.asks
            "last" -> frame.period == FramePeriod.LastPeriod
            "without" -> frame.exclusions.entryIds == setOf("one-off")
            "ex" -> value in frame.exclusions.categoryIds
            "rank" -> frame.rank == value.toInt() && frame.asks == setOf(SpendAsk.RANK)
            "cat" -> frame.categoryIds == setOf(value)
            "date" -> frame.period == LocalDate.parse(value).let { FramePeriod.Dates(it, it) }
            else -> false
        }
    }

    /** LLD 23 §14: at least ten follow-up chains a language; a follow-up changes only what it mentions (SB12). */
    @Test fun followUpChains() {
        val chains = resource("diagnose-chains.txt")
        val failures = mutableListOf<String>()
        for (line in chains) {
            val tongue = language(line.substringBefore('|').trim())
            val steps = line.substringAfter('|').split(" > ").map(String::trim)
            val first = routed(steps.first(), tongue)
            if (first == null) {
                failures += "$line: the first question was not routed"
                continue
            }
            var frame = first.frame
            for (step in steps.drop(1)) {
                val said = step.substringBefore("=>").trim()
                val expected = step.substringAfter("=>").trim().split(' ')
                val next = FrameParser.followUp(Preparer.prepare(PrepareRequest(said, tongue, today, categories)), frame, seen)
                if (expected == listOf("none")) {
                    if (next != null) failures += "$line: '$said' was taken as a follow-up"
                } else if (next == null) {
                    failures += "$line: '$said' was not read as a follow-up"
                } else {
                    followUpWrong(next.frame, next.more, expected).takeIf { it.isNotEmpty() }?.let { failures += "$line: '$said' missed $it" }
                    frame = next.frame
                }
            }
        }
        listOf("en", "hinglish", "hi").forEach { code -> assertTrue(chains.count { it.startsWith("$code |") } >= 10, code) }
        println("GOLDEN chains: ${chains.size - failures.size}/${chains.size}\n${failures.joinToString("\n")}")
        assertEquals(emptyList(), failures)
    }

    /** Every follow-up chip the app offers must be read back, in each language: a chip that does nothing is a dead end. */
    @Test fun everyFollowUpChipIsUnderstood() {
        val base = checkNotNull(routed("Where did I overspend apart from EMI?", Language.EN)).frame
        for ((tongue, words) in SpendReply.FOLLOW_UP_WORDS) {
            listOf(words.tellMore, words.weekends, words.withoutOneOff, words.whatCanIDo).forEach { chip ->
                assertTrue(
                    FrameParser.followUp(Preparer.prepare(PrepareRequest(chip, tongue, today, categories)), base, seen) != null,
                    "${tongue.stored}: $chip",
                )
            }
        }
    }

    /** LLD 23 §14: messages with several goals. Affordability and budget planning keep their own playbooks. */
    @Test fun multiQuestionMessages() {
        val lines = resource("diagnose-multi.txt")
        val failures = lines.flatMap { line ->
            val tongue = language(line.substringBefore('|').trim())
            line.substringAfter('|').split('|').map(String::trim).mapNotNull { part ->
                val text = part.substringBeforeLast(':').trim()
                val wanted = part.substringAfterLast(':') == "yes"
                val taken = SpendRoute.diagnose(null, parse(text, tongue))
                "$text → ${if (taken) "taken" else "left"}".takeIf { taken != wanted }
            }
        }
        listOf("en", "hinglish", "hi").forEach { code -> assertTrue(lines.count { it.startsWith("$code |") } >= 10, code) }
        println("GOLDEN multi: ${failures.size} wrong parts\n${failures.joinToString("\n")}")
        assertEquals(emptyList(), failures)
    }
}
