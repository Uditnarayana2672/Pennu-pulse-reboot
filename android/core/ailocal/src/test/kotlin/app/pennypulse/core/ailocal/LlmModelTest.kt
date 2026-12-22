package app.pennypulse.core.ailocal

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Test

class LlmModelTest {
    private class Scripted(private val reply: String) : TextGenerator {
        val prompts = mutableListOf<String>()

        override suspend fun generate(prompt: String): String {
            prompts += prompt
            return reply
        }

        override fun close() = Unit
    }

    private val categories = listOf(Option("food", "Food"), Option("shopping", "Shopping"), Option("none", "none fits"))
    private val state = "w 0 zorbing\nw 1 450\na 1 1 1"

    @Test fun aKeywordTheRulesKnowNeverReachesTheModel() = runBlocking {
        val gen = Scripted("Shopping")
        val model = LlmModel("t", gen)
        val picks = model.answer("w 0 lunch\nw 1 450\na 1 1 1", listOf(Question("category[0]", "lunch 450", categories)))
        assertEquals(0, picks.single().index)
        assertTrue(gen.prompts.isEmpty())
    }

    @Test fun anUnsureCategoryIsAskedAndTheModelsPickIsTaken() = runBlocking {
        val gen = Scripted("Food.\n")
        val picks = LlmModel("t", gen).answer(state, listOf(Question("category[0]", "zorbing 450", categories)))
        assertEquals(0, picks.single().index)
        assertEquals(LlmModel.MODEL, picks.single().confidence.permille)
        assertTrue(gen.prompts.single().contains("Food, Shopping"))
    }

    @Test fun aReplyThatDoesNotParseOrPointsNowhereKeepsTheRules() = runBlocking {
        val q = listOf(Question("category[0]", "zorbing 450", categories))
        val rules = RuleModel("r").answer(state, q)
        assertEquals(rules, LlmModel("t", Scripted("I think food")).answer(state, q))
        assertEquals(rules, LlmModel("t", Scripted("Gym")).answer(state, q))
    }

    @Test fun theAmountIsNeverPartOfWhatTheModelReads() = runBlocking {
        val gen = Scripted("Food")
        LlmModel("t", gen).answer(state, listOf(Question("category[0]", "zorbing 450", categories)))
        assertTrue("450" !in gen.prompts.single())
    }
}
