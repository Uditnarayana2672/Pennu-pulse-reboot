package app.pennypulse.core.ai.privacy

import app.pennypulse.core.ai.prepare.Tokeniser
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** P13 part E: the route request's word list gets the same floor as its text, and no word index moves. */
class WordMaskerTest {
    private val hdfc = AccountName("acc-1", "HDFC Bank", aliases = listOf("hdfc wala"))
    private val identity = Identity(names = listOf("Canaryname"), emails = listOf("me@example.com"))

    private fun mask(text: String): Pair<List<String>, ShapedRequest> {
        val parts = OutboundParts(text, identity, listOf(hdfc))
        val shaped = PrivacyFloor.shapeOutbound(parts)
        return WordMasker.mask(Tokeniser.words(text), parts, shaped.table) to shaped
    }

    @Test fun accountNamesOfSeveralWordsAreMaskedWordByWordWithTheSamePlaceholder() {
        val (words, shaped) = mask("paid 500 from HDFC Bank today")
        assertEquals(listOf("paid", "500", "from", "{ACCOUNT_1}", "{ACCOUNT_1}", "today"), words)
        assertEquals("ACCOUNT_1", shaped.accountTokens["acc-1"])
    }

    @Test fun salaryIsMaskedAsTheSameIncomePlaceholderAsTheText() {
        val (words, shaped) = mask("salary aaya 73133 aur chai 20")
        assertEquals("{INCOME_1}", words[2])
        assertTrue("{INCOME_1}" in shaped.text)
        assertEquals(listOf("chai", "20"), words.takeLast(2))
        assertEquals(1, shaped.table.entries.count { it.first.type == PlaceholderType.INCOME })
    }

    @Test fun identityNeverStaysInTheWordList() {
        val (words, _) = mask("Canaryname paid 9876543210 me@example.com")
        assertEquals(listOf("[name]", "paid", "[phone]", "[contact]"), words)
    }

    @Test fun theLintPassesOnMaskedWordsAndCatchesUnmaskedOnes() {
        val (words, shaped) = mask("lunch on HDFC Bank card")
        assertTrue(OutboundLint.leaks(words.joinToString(" "), shaped.table, identity).isEmpty())
        assertEquals(listOf("ACCOUNT_1"), OutboundLint.leaks("lunch on HDFC Bank card", shaped.table, identity))
    }
}
