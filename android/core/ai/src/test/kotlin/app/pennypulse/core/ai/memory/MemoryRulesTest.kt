package app.pennypulse.core.ai.memory

import app.pennypulse.core.ai.harness.MemoryCommand
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.domain.memory.MemoryKind
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.memory.MemoryStatus
import app.pennypulse.domain.memory.MemoryValue
import app.pennypulse.domain.money.Money
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Test

/** P16b part I: which lines reach C4, what the memory commands match, and how remembered values are masked again. */
class MemoryRulesTest {
    private fun line(id: String, kind: MemoryKind, key: String, text: String, values: Map<String, MemoryValue> = emptyMap()) =
        MemoryLine(id, kind, key, text, values, MemoryStatus.ACTIVE, "m", 0, 1, Instant.EPOCH)

    private val lines = listOf(
        line("pref", MemoryKind.PREFERENCE, "answer_length", "Prefers short answers"),
        line("friend", MemoryKind.PERSON, "zeenat:friend", "{P1} is a friend", mapOf("P1" to MemoryValue(text = "Zeenat"))),
        line("word", MemoryKind.CATEGORY_MEANING, "kirana", "kirana means groceries"),
        line("rent", MemoryKind.ROUTINE, "rent", "Rent goes out on the 1st"),
        line("goal", MemoryKind.GOAL, "cycle", "A cycle by March, {G.1}", mapOf("G.1" to MemoryValue(minor = 1_200_000))),
    )

    private fun ids(question: String, vararg tags: String) = MemoryBook.relevant(lines, question, tags.toSet()).map { it.id }.toSet()

    @Test fun preferencesAlwaysGoAndTheRestOnlyWhenTheQuestionPointsAtThem() {
        assertEquals(setOf("pref"), ids("how was my week"))
        assertEquals(setOf("pref", "friend"), ids("what did Zeenat and I spend"))
        assertEquals(setOf("pref", "word"), ids("how much on groceries"))
        assertEquals(setOf("pref", "rent"), ids("is rent due"))
        assertEquals(setOf("pref", "rent", "goal"), ids("can I buy headphones", "can_i_spend"))
        val many = (1..30).map { line("p$it", MemoryKind.PREFERENCE, "k$it", "line $it") }
        assertEquals(10, MemoryBook.relevant(many, "anything", emptySet()).size)
    }

    @Test fun commandsAreReadOnlyWhenTheWholeMessageIsOne() {
        for (about in listOf("what do you know about me?", "What have you learned about me", "mere baare mein kya jaante ho", "मेरे बारे में क्या जानते हो")) {
            assertEquals(MemoryCommand.About, MemoryCommand.parse(about), about)
        }
        for (all in listOf("forget everything about me", "Forget everything.", "sab bhool jao", "सब भूल जाओ")) {
            assertEquals(MemoryCommand.ForgetAll, MemoryCommand.parse(all), all)
        }
        assertEquals(MemoryCommand.Forget("Zeenat"), MemoryCommand.parse("forget about Zeenat"))
        assertEquals(MemoryCommand.Forget("Zeenat"), MemoryCommand.parse("Zeenat ko bhool jao"))
        for (other in listOf("forget it", "forget that", "forget my last entry", "forget the coffee I logged this morning", "I forgot to log 200")) {
            assertNull(MemoryCommand.parse(other), other)
        }
    }

    /** S10b-C7 and canaries: a remembered person, goal amount or summary value never reads out in a request, and fills back. */
    @Test fun rememberedValuesAreMaskedAgainInEveryRequest() {
        val identity = Identity(listOf("Canaryname"), people = listOf("Zeenat"), privateAmounts = listOf(Money(1_200_000)))
        val privacy = PrivacyFloor.agentRequest(identity, emptyList())
        val question = privacy.mask("Canaryname asks: should I and Zeenat save ₹12,000 or 12000?")
        for (secret in listOf("Canaryname", "Zeenat", "12,000", "12000")) assertFalse(secret in question, question)
        assertTrue("{P1}" in question && "{G.1}" in question, question)
        val remembered = privacy.remember(
            "{P7} lent nothing; target {M.9}",
            mapOf("P7" to MemoryValue(text = "Kabeer"), "M.9" to MemoryValue(minor = 5_550_000)),
        )
        assertFalse("Kabeer" in remembered, remembered)
        assertTrue("{P2}" in remembered && "{M.1}" in remembered, remembered)
        assertEquals("Zeenat and Kabeer: ₹12,000, ₹55,500", privacy.fill("{P1} and {P2}: {G.1}, {M.1}").text)
        val leak = privacy.check(buildJsonObject { put("note", "target 55,500 for Kabeer") })
        assertTrue(leak is app.pennypulse.domain.result.PennyResult.Err, "the final lint holds remembered values too")
    }
}
