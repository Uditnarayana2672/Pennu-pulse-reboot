package app.pennypulse.domain.voice

sealed interface TranscriptVerdict {
    /** The text to hand on, only trimmed: the amount readers must see exactly what was said (S8-C11). */
    data class Heard(val text: String) : TranscriptVerdict
    data object NothingHeard : TranscriptVerdict
}

/**
 * S8-C8: Whisper invents text on silence. Empty, punctuation-only, bracketed sound tags and known silence
 * phrases count as nothing heard and are never sent. The list is data: add to it from real recordings (Part F3).
 */
object TranscriptFilter {
    val KNOWN_SILENCE_PHRASES: Set<String> = setOf(
        "thank you",
        "thanks",
        "thanks for watching",
        "thank you for watching",
        "thank you so much for watching",
        "please subscribe",
        "subscribe",
        "you",
        "bye",
        "bye bye",
        "subtitles by the amaraorg community",
        "subtitles by amaraorg",
        "transcribed by",
        "music",
        "applause",
        "silence",
    )

    private val tagOnly = Regex("""^(\s*[\[(][^\])]*[\])]\s*)+$""")

    fun check(raw: String?): TranscriptVerdict {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty() || text.none { it.isLetterOrDigit() } || tagOnly.matches(text)) return TranscriptVerdict.NothingHeard
        val key = text.lowercase()
            .filter { it.isLetterOrDigit() || it.isWhitespace() }
            .split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
        return if (key in KNOWN_SILENCE_PHRASES) TranscriptVerdict.NothingHeard else TranscriptVerdict.Heard(text)
    }
}
