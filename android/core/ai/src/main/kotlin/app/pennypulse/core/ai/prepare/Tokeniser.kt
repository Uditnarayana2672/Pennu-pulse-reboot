package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.Word

/**
 * Splits a message into words with their character spans (LLD 21 §4, D1). A word is a run of non-space characters with sentence
 * punctuation trimmed from its ends; "1,23,456", "1.5k", "₹250", "250/-" and "2x150" stay one word. Segment cuts, notes and
 * slot words all point at these indexes.
 */
object Tokeniser {
    private val TRIM = setOf(',', '.', ';', ':', '!', '?', '।', '(', ')', '"', '\'', '“', '”', '‘', '’', '[', ']')

    fun words(text: String): List<Word> {
        val out = mutableListOf<Word>()
        var i = 0
        while (i < text.length) {
            while (i < text.length && text[i].isWhitespace()) i++
            var start = i
            while (i < text.length && !text[i].isWhitespace()) i++
            var end = i
            while (start < end && text[start] in TRIM) start++
            while (end > start && text[end - 1] in TRIM && !keepsTrailing(text, start, end)) end--
            if (end > start) out += Word(text.substring(start, end), start, end)
        }
        return out
    }

    /** "rs." keeps nothing, but "250/-" keeps its dash: only sentence punctuation is trimmed. */
    private fun keepsTrailing(
        text: String,
        start: Int,
        end: Int,
    ): Boolean = text[end - 1] == '-' && end - start >= 2 && text[end - 2] == '/'
}
