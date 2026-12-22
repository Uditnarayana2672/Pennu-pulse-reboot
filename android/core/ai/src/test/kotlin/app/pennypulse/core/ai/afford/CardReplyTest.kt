package app.pennypulse.core.ai.afford

import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.harness.AskResolver
import app.pennypulse.domain.affordability.AskId
import app.pennypulse.domain.affordability.AskKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A card's buttons send values that are not options; the harness must take them, or the card never goes away (found on a phone). */
class CardReplyTest {
    private val card =
        AskSheet(AskId.A14, AskKind.MULTI, null, emptyList(), multi = true, other = null, skippable = true, confirm = "Use these cuts", skip = "Skip")
    private val ask = TurnAction.Ask("afford_cuts", "Which spending can you cut?", emptyList(), "", emptyList(), card)

    @Test fun cardRepliesAreTaken() {
        assertTrue(card.needsCard)
        listOf("skip:", "cuts:food=500", "form:months=6", "facts:ok", "choice:a,b").forEach { assertEquals(it, AskResolver.option(ask, it)) }
    }

    @Test fun typedWordsAreStillMatchedAsBefore() {
        assertNull(AskResolver.option(ask, "something else entirely"))
    }

    @Test fun anAskWithoutACardTakesNoCardValue() {
        assertNull(AskResolver.option(TurnAction.Ask("confirm", "Sure?", emptyList(), "", emptyList()), "skip:"))
    }
}
