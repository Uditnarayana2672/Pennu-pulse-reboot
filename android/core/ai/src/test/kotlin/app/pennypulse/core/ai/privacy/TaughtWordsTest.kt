package app.pennypulse.core.ai.privacy

import app.pennypulse.domain.result.PennyResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Words the user taught Penny for an account are hidden like its name, and come back as they were written. */
class TaughtWordsTest {
    private val accounts = listOf(AccountName("bank", "HDFC", listOf("outside", "food", "spent")))
    private val written = "Outside food, paid from hdfc"

    private fun privacy() = PrivacyFloor.agentRequest(Identity(), accounts)

    @Test fun fillingGivesBackWhatWasWritten() {
        val privacy = privacy()
        val masked = privacy.mask(written)
        listOf("outside", "food", "hdfc").forEach { assertEquals(false, wordRegex(it).containsMatchIn(masked), masked) }
        // The account's own name comes back as the account is named.
        assertEquals("Outside food, paid from HDFC", privacy.fill(masked).text)
    }

    @Test fun theExplanationCallGivesThemBackAndTheUnderstandingCallSharesOnePlaceholder() {
        val explained = PrivacyFloor.shapeOutbound(OutboundParts(written, Identity(), accounts, keepWords = true))
        assertEquals("Outside food, paid from HDFC", Unmasker.fill(explained.text, explained.table).text)
        val understood = PrivacyFloor.shapeOutbound(OutboundParts(written, Identity(), accounts))
        assertEquals(1, Unmasker.placeholders(understood.text).distinct().size, understood.text)
    }

    @Test fun aSavedQuestionStillGivesThemBack() {
        val first = privacy()
        val masked = first.mask(written)
        val restored = privacy().also { it.restore(first.save()) }
        assertEquals("Outside food, paid from HDFC", restored.fill(masked).text)
    }

    @Test fun aTaughtWordsPlaceholderStillPointsAtItsAccount() {
        val privacy = privacy()
        val token = privacy.mask("outside")
        val held = assertIs<Held.Text>(privacy.resolve(token.removeSurrounding("{", "}")))
        assertEquals("HDFC", held.standsFor)
    }

    @Test fun theSameWordElsewhereInARequestIsNotALeakButTheAccountNameIs() {
        val privacy = privacy()
        privacy.mask(written)
        assertIs<PennyResult.Ok<*>>(privacy.check(buildJsonObject { put("card", "Totals of what you spent on food") }))
        assertIs<PennyResult.Err>(privacy.check(buildJsonObject { put("card", "Paid from HDFC") }))
    }
}
