package app.pennypulse.rules

import java.util.Locale

/** "5 eggs", "2 kg", "1.5 l": a number as written (no floating point) and the word right after it, if any. */
data class Quantity(val amount: String, val unit: String?)

data class NoteTokens(val keywords: List<String>, val quantities: List<Quantity>)

/**
 * LLD 06 §3 tokeniser. Lower-cases, splits on whitespace and punctuation, keeps any script as it is (Devanagari vowel signs
 * are marks, so they stay inside their word), and pulls out quantities. No word lists (PP-D52): every word is compared with the
 * user's own history, so a filler word simply never builds a strong pattern. Numbers are never keywords.
 */
object NoteTokenizer {
    private val word = Regex("""[\p{L}\p{M}\p{N}]+(?:[.,]\p{Nd}+)?""")
    private val numberThenWord = Regex("""^(\p{Nd}+(?:[.,]\p{Nd}+)?)([\p{L}\p{M}]+)$""")
    private val number = Regex("""^\p{Nd}+(?:[.,]\p{Nd}+)?$""")

    fun tokenize(note: String?): NoteTokens {
        if (note.isNullOrBlank()) return NoteTokens(emptyList(), emptyList())
        val raw = word.findAll(note.lowercase(Locale.ROOT)).map { it.value }.toList()
        val keywords = LinkedHashSet<String>()
        val quantities = mutableListOf<Quantity>()
        raw.forEachIndexed { i, token ->
            val glued = numberThenWord.matchEntire(token)
            when {
                glued != null -> {
                    // "2kg": a quantity whose unit is also a word of the note.
                    val unit = glued.groupValues[2]
                    quantities += Quantity(glued.groupValues[1], unit)
                    if (unit.length >= MIN_LENGTH) keywords += unit
                }
                number.matches(token) -> quantities += Quantity(token, raw.getOrNull(i + 1)?.takeUnless { number.matches(it) || numberThenWord.matches(it) })
                token.length >= MIN_LENGTH && token.none { it.isDigit() } -> keywords += token
            }
        }
        return NoteTokens(keywords.toList(), quantities)
    }

    /** One letter carries no pattern ("a", "x"); two already can ("घी", "tv"). */
    private const val MIN_LENGTH = 2
}
