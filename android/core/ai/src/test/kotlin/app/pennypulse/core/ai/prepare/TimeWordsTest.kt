package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** P17 part B: part-of-day words, "around 1" and "just paid" in English, Hinglish and Hindi (LLD 23 §4.1, §4.2). */
class TimeWordsTest {
    private val today = LocalDate.parse("2026-11-24")
    private fun prep(text: String, language: Language = Language.EN): PreparedInput = Preparer.prepare(PrepareRequest(text, language, today))
    private fun PreparedInput.parts() = dayparts.map { it.daypart }

    @Test fun yesterdayAroundOneLunchIsAnApproxOnePmYesterdayAndOneAmount() {
        val p = prep("yesterday around 1, lunch 180")
        assertEquals(listOf(LocalTime.of(13, 0)), p.times.map { it.value })
        assertTrue(p.times.single().approx)
        assertEquals(listOf(Money(18_000)), p.amounts.map { it.value })
        assertEquals(listOf(today.minusDays(1)), p.dates.map { it.value })
        assertEquals(listOf(Daypart.LUNCH), p.parts())
    }

    @Test fun aroundTenAloneIsStillTheAmount() {
        val p = prep("spent around 10 on chai")
        assertEquals(emptyList(), p.times)
        assertEquals(listOf(Money(1_000)), p.amounts.map { it.value })
    }

    @Test fun hinglishLagbhagOneBajeIsApprox() {
        val p = prep("kal lagbhag 1 baje lunch 180 diye", Language.HINGLISH)
        assertEquals(LocalTime.of(13, 0), p.times.single().value)
        assertTrue(p.times.single().approx)
        assertEquals(listOf(Money(18_000)), p.amounts.map { it.value })
    }

    @Test fun hinglishOneBajeKeAaspaasIsApprox() {
        val p = prep("dopahar 1 baje ke aaspaas 180 diye", Language.HINGLISH)
        assertEquals(LocalTime.of(13, 0), p.times.single().value)
        assertTrue(p.times.single().approx)
    }

    @Test fun hindiKareebEkBajeIsApprox() {
        val p = prep("कल करीब 1 बजे लंच 180", Language.HI)
        assertEquals(LocalTime.of(13, 0), p.times.single().value)
        assertTrue(p.times.single().approx)
        assertEquals(listOf(Daypart.LUNCH), p.parts())
    }

    @Test fun anExactTimeIsNotApprox() {
        val p = prep("paid 180 at 1:05 pm")
        assertEquals(LocalTime.of(13, 5), p.times.single().value)
        assertTrue(!p.times.single().approx)
    }

    @Test fun partsOfTheDayInThreeLanguages() {
        assertEquals(listOf(Daypart.LUNCH, Daypart.DINNER), prep("lunch 180, auto 120, dinner 250").parts())
        assertEquals(listOf(Daypart.MORNING), prep("nashta 40", Language.HINGLISH).parts())
        assertEquals(listOf(Daypart.DINNER), prep("khaana raat ka 250", Language.HINGLISH).parts())
        assertEquals(listOf(Daypart.DINNER), prep("raat ka khana 250", Language.HINGLISH).parts())
        assertEquals(listOf(Daypart.LUNCH), prep("dopahar ka khana 150", Language.HINGLISH).parts())
        assertEquals(listOf(Daypart.EVENING), prep("shaam ko chai 20", Language.HINGLISH).parts())
        assertEquals(listOf(Daypart.DINNER), prep("रात का खाना 250", Language.HI).parts())
        assertEquals(listOf(Daypart.MORNING), prep("सुबह नाश्ता 40", Language.HI).parts().distinct())
    }

    @Test fun justPaidInThreeLanguages() {
        assertEquals(1, prep("just paid 180 for lunch").justNow.size)
        assertEquals(1, prep("abhi 180 diye lunch ke", Language.HINGLISH).justNow.size)
        assertEquals(1, prep("अभी अभी 180 दिए", Language.HI).justNow.size)
    }

    @Test fun abhiAboutTheFutureOrTillNowIsNotJustPaid() {
        assertEquals(0, prep("abhi tak 500 kharch", Language.HINGLISH).justNow.size)
        assertEquals(0, prep("abhi 500 dena hai", Language.HINGLISH).justNow.size)
    }
}
