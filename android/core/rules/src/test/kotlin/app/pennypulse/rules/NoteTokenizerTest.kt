package app.pennypulse.rules

import kotlin.test.Test
import kotlin.test.assertEquals

/** A4 / FC-38: one tokeniser for English, Hinglish and Hindi script; quantities come out, numbers never become keywords. */
class NoteTokenizerTest {
    private fun keywords(note: String?) = NoteTokenizer.tokenize(note).keywords

    @Test fun englishIsLowerCasedAndSplitOnSpacesAndPunctuation() {
        assertEquals(listOf("eggs", "milk", "bread"), keywords("Eggs, milk & BREAD!"))
        assertEquals(listOf(Quantity("5", "eggs")), NoteTokenizer.tokenize("5 eggs").quantities)
        assertEquals(listOf("eggs"), keywords("5 eggs"))
    }

    @Test fun hinglishWordsAreJustWords() {
        val t = NoteTokenizer.tokenize("doodh 2 packet, sabzi")
        assertEquals(listOf("doodh", "packet", "sabzi"), t.keywords)
        assertEquals(listOf(Quantity("2", "packet")), t.quantities)
    }

    @Test fun devanagariKeepsItsVowelSignsAndDigits() {
        val t = NoteTokenizer.tokenize("५ अंडे और दूध")
        assertEquals(listOf("अंडे", "और", "दूध"), t.keywords)
        assertEquals(listOf(Quantity("५", "अंडे")), t.quantities)
    }

    @Test fun gluedAndDecimalQuantities() {
        val t = NoteTokenizer.tokenize("2kg rice, 1.5 l oil")
        assertEquals(listOf(Quantity("2", "kg"), Quantity("1.5", "l")), t.quantities)
        assertEquals(listOf("kg", "rice", "oil"), t.keywords, "one letter is too short to carry a pattern")
    }

    @Test fun emptyAndRepeatedNotes() {
        assertEquals(emptyList(), keywords(null))
        assertEquals(emptyList(), keywords("   "))
        assertEquals(listOf("tea"), keywords("tea tea TEA"))
    }
}
