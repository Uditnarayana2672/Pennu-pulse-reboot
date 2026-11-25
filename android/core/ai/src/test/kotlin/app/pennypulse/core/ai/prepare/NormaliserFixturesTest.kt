package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.Language
import app.pennypulse.formats.NormaliserDateRange
import app.pennypulse.formats.NormaliserFixtures
import java.io.File
import java.time.LocalDate
import kotlin.test.assertTrue
import kotlin.test.fail
import org.junit.Test

/**
 * P13 D5: every handwritten fixture in en, hinglish and hi gives exactly the expected candidates: amounts in word order, computed
 * products and remainders, dates, times, and which amounts are marked with ₹ / rs / rupees. Failures are listed together.
 */
class NormaliserFixturesTest {
    private val dir = listOf(File("../formats/src/test/resources/normaliser"), File("core/formats/src/test/resources/normaliser")).first { it.exists() }

    private fun run(
        file: String,
        language: Language,
    ) {
        val fixtures = NormaliserFixtures.parse(File(dir, "$file.json").readText())
        assertTrue(fixtures.cases.size >= 100, "$file: at least 100 cases (D5)")
        val problems = fixtures.cases.mapNotNull { c ->
            val p = Preparer.prepare(PrepareRequest(c.text, language, LocalDate.parse(c.today)))
            val plain = p.amounts.filterNot { it.computed }
            val got = mapOf(
                "amounts" to plain.map { it.value.minor },
                "computed" to p.amounts.filter { it.computed }.map { it.value.minor },
                "dates" to p.dates.map { it.value.toString() },
                "times" to p.times.map { it.value.toString() },
                "strong" to plain.filter { it.strong }.map { it.value.minor },
            )
            val want = mapOf("amounts" to c.amounts, "computed" to c.computed, "dates" to c.dates, "times" to c.times, "strong" to c.strong)
            val ranges = p.dateRanges.map {
                NormaliserDateRange(it.from?.toString(), it.to?.toString(), it.weekdays.map { day -> day.name }, it.period?.name)
            }
            if (c.dateRanges != null && c.dateRanges != ranges) {
                "'${c.text}' expected ${c.dateRanges}, got $ranges"
            } else if (got == want) {
                null
            } else {
                "'${c.text}'\n   want $want\n   got  $got"
            }
        }
        if (problems.isNotEmpty()) fail("$file: ${problems.size} of ${fixtures.cases.size} wrong\n" + problems.joinToString("\n"))
    }

    @Test fun english() = run("en", Language.EN)

    @Test fun hinglish() = run("hinglish", Language.HINGLISH)

    @Test fun hindi() = run("hi", Language.HI)
}
