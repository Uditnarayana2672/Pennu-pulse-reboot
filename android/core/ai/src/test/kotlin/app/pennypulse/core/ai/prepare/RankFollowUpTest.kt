package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.QuestionFrame
import app.pennypulse.domain.behaviour.RankBy
import app.pennypulse.domain.behaviour.SpendAsk
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** Found on a phone on 29 Nov 2026: "and the third highest?" ranked by spend straight after a list of overruns. */
class RankFollowUpTest {
    private val categories = listOf(CategoryOption("food", "Food", false), CategoryOption("rent", "Rent", false))

    private fun basis(text: String, previous: QuestionFrame, language: Language = Language.EN): RankBy {
        val input = Preparer.prepare(PrepareRequest(text, language, LocalDate.parse("2026-11-29"), categories))
        return checkNotNull(FrameParser.followUp(input, previous, emptyList()), { text }).frame.rankBy
    }

    private val overspent = QuestionFrame(asks = setOf(SpendAsk.OVERRUN, SpendAsk.WHEN))

    @Test fun afterAListOfOverrunsThePlaceIsByOverrun() {
        assertEquals(RankBy.OVERRUN, basis("And the third highest?", overspent))
        assertEquals(RankBy.OVERRUN, basis("Aur teesra sabse?", overspent, Language.HINGLISH))
        assertEquals(RankBy.OVERRUN, basis("और तीसरा सबसे?", overspent, Language.HI))
        val ranked = QuestionFrame(asks = setOf(SpendAsk.RANK), rank = 2, rankBy = RankBy.OVERRUN)
        assertEquals(RankBy.OVERRUN, basis("And the third highest?", ranked))
    }

    @Test fun afterASpendingListItStaysBySpend() {
        assertEquals(RankBy.SPEND, basis("And the third highest?", QuestionFrame(asks = setOf(SpendAsk.RANK))))
        assertEquals(RankBy.SPEND, basis("And the third highest?", QuestionFrame(asks = setOf(SpendAsk.TOTAL))))
        // One category's answer is no list of overruns.
        assertEquals(RankBy.SPEND, basis("And the third highest?", overspent.copy(categoryIds = setOf("food"))))
    }

    @Test fun theUsersOwnBasisWins() {
        assertEquals(RankBy.SPEND, basis("And the third highest spend?", overspent))
        assertEquals(RankBy.OVERRUN, basis("And the third most over budget?", QuestionFrame(asks = setOf(SpendAsk.RANK))))
    }

    /** Limits are for the whole period, so chosen days can only be ranked by what was spent on them. */
    @Test fun chosenDaysAreRankedBySpend() {
        val weekends = overspent.copy(weekdays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
        assertEquals(RankBy.SPEND, basis("And the third highest?", weekends))
        val ranked = QuestionFrame(asks = setOf(SpendAsk.RANK), rank = 3, rankBy = RankBy.OVERRUN)
        assertEquals(RankBy.SPEND, basis("What about weekends?", ranked))
    }
}
