package app.pennypulse.core.ai.privacy

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.BehaviourEngine
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.CategoryFacts
import app.pennypulse.domain.behaviour.Claim
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.FindingSlots
import app.pennypulse.domain.behaviour.FindingTemplates
import app.pennypulse.domain.behaviour.FindingType
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.LedgerSlice
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.RoutineKey
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.behaviour.TimeBasis
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import java.time.LocalTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * LLD 23 §14 property: no finding's own sentence says more than it allows. Over random ledgers with habits, spikes, times and money
 * back, every sentence in every language goes through the same claim guard the model's answer does.
 */
class FindingClaimsPropertyTest {
    private val periods = (8..11).map { m -> PeriodSpan("p$m", LocalDate.of(2026, m, 1), LocalDate.of(2026, m, 1).plusMonths(1).minusDays(1)) }
    private val today = LocalDate.parse("2026-11-20")

    private fun ledger(random: Random): LedgerSlice {
        val notes = listOf("alpha", "beta", null, null)
        var n = 0
        val days = generateSequence(LocalDate.parse("2026-08-01")) { it.plusDays(1) }.takeWhile { it <= today }.toList()
        val entries = days.flatMap { day ->
            val habits = listOfNotNull(
                entry("h${n++}", day, 180, "food", "alpha", LocalTime.of(13, random.nextInt(30))).takeIf { day.dayOfWeek.value <= 5 && random.nextInt(8) > 0 },
                entry("s${n++}", day, 35, "food", null, LocalTime.of(16, random.nextInt(20))).takeIf { random.nextInt(3) > 0 },
            )
            val spike = listOfNotNull(entry("x${n++}", day, 2_500L + random.nextInt(900), "food", "beta", null).takeIf { random.nextInt(35) == 0 })
            val other = List(random.nextInt(3)) {
                entry("o${n++}", day, 20L + random.nextInt(400), listOf("transport", "bills")[random.nextInt(2)], notes[random.nextInt(4)], null)
            }
            habits + spike + other
        }
        val categories = listOf("food" to 6_000L, "transport" to 3_000L, "bills" to 2_000L)
            .associate { (id, limit) -> id to CategoryFacts(id, id.replaceFirstChar(Char::uppercase), id, 3, Money.rupees(limit)) }
        return LedgerSlice(periods, entries, categories)
    }

    private fun entry(id: String, day: LocalDate, rupees: Long, category: String, note: String?, clock: LocalTime?) = SpendEntry(
        id, day, Money.rupees(rupees), category, category.replaceFirstChar(Char::uppercase), note, day,
        basis = if (clock == null) TimeBasis.UNKNOWN else TimeBasis.USER_EXACT, clock = clock, daypart = clock?.let { Daypart.of(it) },
    )

    @Test fun noFindingSentenceSaysMoreThanItAllows() {
        val random = Random(29)
        val failures = mutableListOf<String>()
        val seen = mutableSetOf<FindingType>()
        repeat(25) {
            val slice = ledger(random)
            val asks = SpendAsk.entries.toSet()
            listOf(QuestionFrame(asks = asks), QuestionFrame(asks = asks, categoryIds = setOf("food"))).forEach { frame ->
                val analysis = checkNotNull(BehaviourEngine().analyse(slice, frame, today, BehaviourRules()))
                analysis.findings.forEach { finding ->
                    seen += finding.type
                    // The user's own words a sentence may repeat, exactly as the tool grants them.
                    val own = finding.metrics.values.flatMap { value ->
                        when (value) {
                            is FindingValue.Note -> listOf(value.text)
                            is FindingValue.Names -> value.names
                            is FindingValue.Subject -> listOfNotNull(value.category, (value.key as? RoutineKey.Words)?.note)
                            else -> emptyList()
                        }
                    }
                    Language.entries.forEach { language ->
                        val text = FindingTemplates.render(finding, language, FindingSlots.Plain, 2026)
                        val broken = ClaimGuard.violations(text, language, finding.allowedClaims, own, emptyMap())
                        if (broken.isNotEmpty()) failures += "${finding.templateKey} ${language.stored} $broken: $text"
                    }
                }
            }
        }
        assertTrue(seen.size >= 15, "the ledgers must reach many finding types, got ${seen.size}: $seen")
        assertEquals(emptyList(), failures.distinctBy { it.substringBefore(':') })
    }

    /**
     * The same for every template, reached by the ledgers or not: with its placeholders taken out, a sentence may use only the words
     * its finding type can earn. [EARNED] lists the templates whose findings carry more than ledger claims, and which claims.
     */
    @Test fun everyTemplatesOwnWordsAreAllowed() {
        val broken = FindingTemplates.KEYS.flatMap { key ->
            Language.entries.mapNotNull { language ->
                val words = FindingTemplates.text(key, language).replace(Regex("""\{[a-z_]+\}"""), " ")
                val earned = setOf(Claim.LEDGER, Claim.SAME_DAY) + EARNED.filterKeys { key == it || key.startsWith("$it.") }.values.flatten()
                ClaimGuard.violations(words, language, earned, emptyList(), emptyMap()).takeIf { it.isNotEmpty() }?.let { "$key ${language.stored} $it" }
            }
        }
        assertEquals(emptyList(), broken)
    }

    private companion object {
        // An order of events needs usable times (the detector grants SEQUENCE only then); a late-night habit is made of them.
        val EARNED = mapOf("sequence" to setOf(Claim.SEQUENCE), "add_on.after" to setOf(Claim.SEQUENCE), "late_night" to setOf(Claim.TIME))
    }
}
