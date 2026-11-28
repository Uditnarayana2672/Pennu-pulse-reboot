package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.harness.SpendChoiceCommand.Flexible
import app.pennypulse.core.ai.harness.SpendChoiceCommand.Hide
import app.pennypulse.core.ai.harness.SpendChoiceCommand.Keep
import app.pennypulse.core.ai.harness.SpendChoiceCommand.Name
import app.pennypulse.domain.behaviour.PreferenceValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The typed commands and replies of P17 part G in English, Hinglish and Hindi (DS-26). Invented test words. */
class SpendChoiceCommandTest {
    private fun parse(text: String) = SpendChoiceCommand.parse(text)

    @Test fun english() {
        assertEquals(Hide(null), parse("Don't show this again."))
        assertEquals(Hide("chai"), parse("stop showing chai"))
        assertEquals(Keep(null, thisPeriod = true), parse("Keep it this month"))
        assertEquals(Keep("food", thisPeriod = false), parse("keep food"))
        assertEquals(Flexible("food", thisPeriod = false), parse("Food is usually flexible"))
        assertEquals(Flexible("chai", thisPeriod = true), parse("I can cut chai this month"))
        assertEquals(Name("office lunch", occasion = false), parse("Call these office lunch"))
        assertEquals(Name("outing", occasion = true), parse("Yes, that was one outing"))
    }

    @Test fun hinglish() {
        assertEquals(Hide(null), parse("ye dobara mat dikhana"))
        assertEquals(Keep(null, thisPeriod = true), parse("ise is mahine rehne do"))
        assertEquals(Flexible("chai", thisPeriod = false), parse("chai kam kar sakta hoon"))
        assertEquals(Name("office lunch", occasion = false), parse("ise office lunch bolo"))
        assertEquals(Name("outing", occasion = true), parse("woh ek outing tha"))
    }

    @Test fun hindi() {
        assertEquals(Hide(null), parse("यह दोबारा मत दिखाना"))
        assertEquals(Keep(null, thisPeriod = true), parse("इसे इस महीने रहने दो"))
        assertEquals(Flexible("चाय", thisPeriod = false), parse("चाय कम कर सकता हूँ"))
        assertEquals(Name("चाय", occasion = false), parse("इन्हें चाय कहो"))
        assertEquals(Name("आउटिंग", occasion = true), parse("वह एक आउटिंग था"))
    }

    @Test fun ordinaryMessagesAreNotCommands() {
        listOf("What about weekends?", "chai 35", "show me food this month", "that was expensive", "call it 40 rupees", "why is food so high")
            .forEach { assertNull(parse(it), it) }
    }

    @Test fun onlyAClearAnswerSavesAChoice() {
        fun choice(text: String) = SpendAskReply.choice(text, "p11")
        assertEquals(SpendAnswer(PreferenceValue.Flexibility(4), null), choice(SpendChoiceTexts.USUALLY))
        assertEquals(SpendAnswer(PreferenceValue.Flexibility(4), "p11"), choice("sirf is mahine"))
        assertEquals(SpendAnswer(PreferenceValue.Protect, null), choice("इन्हें रहने दें"))
        assertEquals(SpendAnswer(PreferenceValue.Protect, "p11"), choice("keep it this month"))
        assertNull(choice("maybe later"))
        assertNull(SpendAskReply.choice("keep it this month", null))
    }
}
