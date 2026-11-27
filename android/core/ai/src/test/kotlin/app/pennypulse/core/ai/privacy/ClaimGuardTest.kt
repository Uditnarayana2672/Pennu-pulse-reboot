package app.pennypulse.core.ai.privacy

import app.pennypulse.core.ai.tools.ClaimGrant
import app.pennypulse.core.ai.tools.ToolResult
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.BehaviourEngine
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.CategoryFacts
import app.pennypulse.domain.behaviour.Claim
import app.pennypulse.domain.behaviour.FindingSlots
import app.pennypulse.domain.behaviour.FindingTemplates
import app.pennypulse.domain.behaviour.FindingValue
import app.pennypulse.domain.behaviour.LedgerSlice
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.RoutineKey
import app.pennypulse.domain.behaviour.SpendAsk
import app.pennypulse.domain.behaviour.SpendEntry
import app.pennypulse.domain.behaviour.TimeBasis
import app.pennypulse.domain.behaviour.WhatIf
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject

/** P17 part D: the claim guard (LLD 23 §5.10, SB4), and the property that no finding's own sentence claims more than it allows. */
class ClaimGuardTest {
    private fun check(text: String, language: Language = Language.EN, granted: Set<Claim> = emptySet(), words: List<String> = emptyList()) =
        ClaimGuard.violations(text, language, granted, words, emptyMap())

    @Test fun placePurposeItemOrderCauseAndJudgmentNeedEvidence() {
        assertEquals(listOf("office"), check("Your office lunch rose."))
        assertEquals(listOf("egg puff", "puff"), check("An egg puff each time."))
        assertEquals(listOf("after"), check("You logged it after the ride."))
        assertTrue(check("You partied; that was unnecessary.").containsAll(listOf("partied", "unnecessary")))
        assertEquals(listOf("because"), check("It rose because of Friday."))
        assertEquals(listOf("always"), check("You always do this."))
    }

    @Test fun aGrantedClaimOrTheUsersOwnWordLetsItThrough() {
        assertEquals(emptyList(), check("After the ride, dinner.", granted = setOf(Claim.SEQUENCE)))
        assertEquals(emptyList(), check("Your office lunch rose.", words = listOf("office lunch")))
        assertEquals(emptyList(), check("Between 3:05 pm and 3:50 pm.", granted = setOf(Claim.TIME)))
        assertEquals(listOf("pm"), check("Around 3 pm."))
        assertEquals(listOf("wasteful"), check("A wasteful week.", granted = Claim.entries.toSet()), "a judgment is never granted")
    }

    @Test fun hinglishAndHindiWordsAreGuardedToo() {
        assertEquals(listOf("ke baad"), check("Ride ke baad dinner hua.", Language.HINGLISH))
        assertEquals(listOf("फ़िज़ूल"), check("यह फ़िज़ूल खर्च था।", Language.HI))
        assertEquals(listOf("क्योंकि"), check("बढ़ा क्योंकि बाहर गए।", Language.HI))
    }

    @Test fun configAddsWordsAndNeverRemovesThem() {
        val extra = mapOf("en" to mapOf("item" to setOf("momo")))
        assertEquals(listOf("tea", "momo"), ClaimGuard.violations("Tea and momo.", Language.EN, emptySet(), emptyList(), extra))
    }

    @Test fun theGuardSurvivesAnAskAndResume() {
        val privacy = PrivacyFloor.agentRequest(Identity(), emptyList())
        privacy.include(
            ToolResult(
                "r1",
                listOf("x"),
                JsonObject(emptyMap()),
                mapOf("r1.F1.total" to Held.Amount(Money(100))),
                claims = ClaimGrant(mapOf("r1.F1" to setOf(Claim.SEQUENCE)), listOf("lunch")),
            ),
        )
        val restored = PrivacyFloor.agentRequest(Identity(), emptyList()).also { it.restore(privacy.save()) }
        assertEquals(emptyList(), restored.claimViolations("{r1.F1.total} after lunch", Language.EN))
        assertEquals(listOf("after"), restored.claimViolations("after lunch", Language.EN), "an uncited finding grants nothing")
    }

    /** LLD 23 §14 property: no finding text exceeds its allowed claims, in any language, with only the user's own words to repeat. */
    @Test fun noFindingSentenceClaimsMoreThanItsFindingAllows() {
        val findings = fixtureFindings()
        assertTrue(findings.map { it.type }.toSet().size >= 12, "the fixtures should cover many finding types: ${findings.map { it.type }.toSet()}")
        for (finding in findings) {
            val words = finding.metrics.values.flatMap { value ->
                when (value) {
                    is FindingValue.Note -> listOf(value.text)
                    is FindingValue.Names -> value.names
                    is FindingValue.Subject -> listOfNotNull(value.category, (value.key as? RoutineKey.Words)?.note)
                    else -> emptyList()
                }
            }
            for (language in Language.entries) {
                val sentence = FindingTemplates.render(finding, language, FindingSlots.Plain, 2026)
                assertEquals(
                    emptyList(),
                    ClaimGuard.violations(sentence, language, finding.allowedClaims, words, emptyMap()),
                    "${finding.templateKey} (${language.stored}): $sentence",
                )
            }
        }
    }

    private var seq = 0

    private fun entry(date: LocalDate, rupees: Long, category: String, note: String? = null, time: LocalTime? = null, batch: String? = null) =
        SpendEntry(
            "p${++seq}", date, Money.rupees(rupees), category, category.replaceFirstChar(Char::uppercase), note, date,
            basis = if (time == null) {
                TimeBasis.UNKNOWN
            } else if (batch == null) {
                TimeBasis.USER_EXACT
            } else {
                TimeBasis.LOGGING
            },
            clock = time, loggingSessionId = batch,
        )

    private fun fixtureFindings(): List<app.pennypulse.domain.behaviour.Finding> {
        val start = LocalDate.parse("2026-08-01")
        val today = LocalDate.parse("2026-11-24")
        val periods = (8..11).map { m -> PeriodSpan("p$m", LocalDate.of(2026, m, 1), LocalDate.of(2026, m, 1).plusMonths(1).minusDays(1)) }
        val days = generateSequence(start) { it.plusDays(1) }.takeWhile { it <= today }.toList()
        val weekdays = days.filter { it.dayOfWeek.value <= 5 }
        val entries = weekdays.filter { it.dayOfMonth % 2 == 0 }.map { entry(it, 180, "food", "thali", LocalTime.of(13, 5)) } +
            weekdays.map { entry(it, 35, "food", "bakery", LocalTime.of(23, 0)) } +
            days.map { entry(it, 20 + it.dayOfMonth.toLong() % 3, "other", "misc ${it.toEpochDay() % 26}") } +
            days.map { entry(it, 60, "transport") } +
            listOf(
                entry(LocalDate.parse("2026-11-21"), 3_000, "food", "dinner on our Church Street evening", LocalTime.of(20, 30)),
                entry(LocalDate.parse("2026-11-21"), 900, "transport", "Church Street", LocalTime.of(19, 0)),
                entry(LocalDate.parse("2026-11-14"), 3_500, "food", "team meal"),
                entry(LocalDate.parse("2026-11-14"), 800, "transport"),
                entry(LocalDate.parse("2026-09-14"), 2_800, "food", "team meal"),
                entry(LocalDate.parse("2026-10-14"), 3_100, "food", "team meal"),
                entry(LocalDate.parse("2026-11-23"), 99, "fun", "game"),
                entry(LocalDate.parse("2026-11-23"), 99, "fun", "game"),
            )
        val categories = mapOf(
            "food" to CategoryFacts("food", "Food", "food", 3, Money.rupees(8_000)),
            "transport" to CategoryFacts("transport", "Transport", "transport", 3, Money.rupees(2_000)),
            "other" to CategoryFacts("other", "Other", "other", 3),
            "fun" to CategoryFacts("fun", "Fun", null, 3),
        )
        val slice = LedgerSlice(periods, entries, categories, incoming = listOf(entry(LocalDate.parse("2026-11-23"), 1_750, "food", "meal share")))
        val engine = BehaviourEngine()
        val asks = setOf(SpendAsk.OVERRUN, SpendAsk.TOTAL, SpendAsk.WHEN, SpendAsk.WHY, SpendAsk.PATTERNS, SpendAsk.OCCASION_COST, SpendAsk.FORECAST)
        val whatIf = QuestionFrame(asks = setOf(SpendAsk.FORECAST), whatIfs = listOf(WhatIf.MoreOccasion(Money.rupees(500))))
        return listOf(QuestionFrame(asks = asks), QuestionFrame(asks = asks, categoryIds = setOf("food")), whatIf)
            .flatMap { checkNotNull(engine.analyse(slice, it, today, BehaviourRules())).findings }
    }
}
