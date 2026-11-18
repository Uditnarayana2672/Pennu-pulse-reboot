package app.pennypulse.feature.add

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.rules.InsightKind
import app.pennypulse.rules.PostLogCard
import app.pennypulse.rules.PostLogWhy
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** B4 / C4: how each card is worded for the toast's second line, and the one sentence a tap shows ("Why this?"). */
@RunWith(RobolectricTestRunner::class)
class PostLogLineTest {
    private val res = ApplicationProvider.getApplicationContext<Context>().resources
    private val string: (Int, Array<Any>) -> String = { id, args -> res.getString(id, *args) }

    @Test fun aWarningReadsLikeTheNoteAndExplainsTheCrossing() {
        val line = postLogLine(PostLogCard.Warning("Food", 82, 80), string)
        assertEquals("Food now 82% used", line.text)
        assertEquals("This save took Food past 80% of its limit for the month.", line.why)
    }

    @Test fun aQuoteShowsItsAttributionWhenItHasOne() {
        val why = PostLogWhy.RepeatedSmall("Food", 3, 7)
        assertEquals("“A small leak.” — Penny Pulse", postLogLine(PostLogCard.Quote("q", "A small leak.", "Penny Pulse", why), string).text)
        assertEquals("“A small leak.”", postLogLine(PostLogCard.Quote("q", "A small leak.", null, why), string).text)
        assertEquals("Shown because you have logged 3 small Food entries in the last 7 days.", postLogLine(PostLogCard.Quote("q", "x", null, why), string).why)
    }

    @Test fun anInsightShowsItsOwnWordingAndNeverAddsAnAttribution() {
        val line = postLogLine(PostLogCard.Insight("i", "12 days logged in a row.", PostLogWhy.Insight(InsightKind.STREAK)), string)
        assertEquals("12 days logged in a row.", line.text)
        assertEquals("Shown because you are on a streak of days logged.", line.why)
    }

    @Test fun everyReasonHasASentenceWithItsFigures() {
        val sentences = listOf(
            PostLogWhy.EssentialSpend("Rent") to "Rent",
            PostLogWhy.BudgetState("Food", 85) to "85%",
            PostLogWhy.BigPurchase("Food", 4) to "4×",
            PostLogWhy.RepeatedSmall("Food", 3, 7) to "7 days",
            PostLogWhy.Income to "income",
            PostLogWhy.StreakMilestone(30) to "30 days",
        ) + InsightKind.entries.map { PostLogWhy.Insight(it) to "Shown because" }
        sentences.forEach { (why, figure) ->
            val sentence = whySentence(why, string)
            assertNotNull(sentence)
            assertTrue(sentence.startsWith("Shown because"), sentence)
            assertTrue(figure in sentence, "$figure in: $sentence")
        }
        assertEquals(sentences.size, sentences.map { whySentence(it.first, string) }.toSet().size, "every reason reads differently")
    }
}
