package app.pennypulse.domain.memory

import java.time.Instant

/** A line the model proposes, exactly as it wrote it. The evidence is a quote from one message of the masked transcript. */
data class MemoryCandidate(
    val kind: String,
    val key: String,
    val text: String,
    val messageId: String,
    val quote: String,
    val relation: String? = null,
    /** The id of an existing line this one corrects ("my goal is a car now"). */
    val replaces: String? = null,
)

/** A transcript message as the model saw it ([masked]) and as it really is ([original]). */
data class SourceMessage(val id: String, val fromUser: Boolean, val original: String, val masked: String, val saidAt: Instant)

enum class Rejection { KIND, NOT_THE_USERS_WORDS, NO_SPAN, NOT_GROUNDED, SENSITIVE, DUPLICATE, OLDER }

sealed interface Verdict {
    /** [replaces] are lines this one takes the place of (AL-34). */
    data class Accept(
        val kind: MemoryKind,
        val key: String,
        val textMasked: String,
        val values: Map<String, MemoryValue>,
        val status: MemoryStatus,
        val sourceStart: Int,
        val sourceEnd: Int,
        val replaces: List<String>,
    ) : Verdict

    data class Reject(val why: Rejection) : Verdict
}

/**
 * S10b-C6: a line is saved only when it comes from the user's own words. Its evidence must be a quote in a USER message, and what it
 * says must be in that quote: the thing it is about, every name and every number, and most of its other words. So a model's guess is
 * refused even when it points at a real message (AL-32). Sensitive facts are refused (AL-36), as are repeats.
 */
object MemoryValidator {
    private const val MAX_TEXT = 140
    private const val MIN_QUOTE = 3
    private const val STEM = 4

    private val PREFERENCE_SLOTS = setOf("answer_length", "language", "tone", "strictness")
    private val PREFERENCE_CUES = Regex(
        """answer|repl|short|brief|long|detail|simple|hinglish|hindi|english|strict|tone|prefer|always|never|don't|jawab|chhota|chota|""" +
            """seedha|batao|bolo|जवाब|छोटा|सीधा|बताओ|हिंदी|अंग्रेज़ी""",
        RegexOption.IGNORE_CASE,
    )
    private val SPACES = Regex("""\s+""")
    private val NUMBER = Regex("""\d+(?:[.,]\d+)*""")
    private val WORD = Regex("""[\p{L}\p{M}\p{N}]+""")

    /** Words that carry no claim of their own, so a paraphrase may add them. */
    private val FILLER = setOf(
        "a", "an", "the", "is", "are", "am", "be", "to", "of", "on", "in", "for", "with", "and", "or", "my", "i", "we", "me", "user",
        "means", "mean", "prefers", "prefer", "likes", "wants", "want", "goal", "keeps", "keep", "goes", "out", "paid", "pays", "every",
        "month", "monthly", "by", "at", "as", "it", "its", "their", "they", "them", "matlab", "hai", "hain", "ka", "ki", "ke", "ko",
        "se", "mera", "meri", "है", "का", "की", "के", "को", "से", "मतलब",
    )

    fun check(
        candidate: MemoryCandidate,
        source: SourceMessage?,
        values: (String) -> MemoryValue?,
        existing: List<MemoryLine>,
        existingIds: Map<String, String> = emptyMap(),
    ): Verdict {
        val kind = MemoryKind.parse(candidate.kind) ?: return Verdict.Reject(Rejection.KIND)
        if (source == null || !source.fromUser) return Verdict.Reject(Rejection.NOT_THE_USERS_WORDS)
        val quote = candidate.quote.tidy()
        if (quote.length < MIN_QUOTE || !source.masked.tidy().contains(quote, ignoreCase = true)) return Verdict.Reject(Rejection.NO_SPAN)
        val span = locate(quote, source.original) ?: return Verdict.Reject(Rejection.NO_SPAN)
        val text = candidate.text.tidy()
        if (text.isEmpty() || text.length > MAX_TEXT) return Verdict.Reject(Rejection.NOT_GROUNDED)

        // What is sensitive is judged on the whole sentence the quote sits in, as the user really wrote it.
        if (SensitiveWords.topic(text) != null || SensitiveWords.topic(sentence(source.original, span)) != null) {
            return Verdict.Reject(Rejection.SENSITIVE)
        }
        val used = (PLACEHOLDER.findAll(text) + PLACEHOLDER.findAll(candidate.key)).map { it.value }.distinct().toList()
        val held = used.associate { it.removeSurrounding("{", "}") to values(it.removeSurrounding("{", "}")) }
        if (held.values.any { it == null } || !grounded(kind, candidate, text, quote)) return Verdict.Reject(Rejection.NOT_GROUNDED)
        if (held.values.any { v -> v?.text?.let(SensitiveWords::topic) != null }) return Verdict.Reject(Rejection.SENSITIVE)

        val lineValues = held.mapValues { checkNotNull(it.value) }
        val key = key(kind, candidate, lineValues) ?: return Verdict.Reject(Rejection.NOT_GROUNDED)
        return place(kind, key, text, lineValues, span, source.saidAt, candidate.replaces?.let(existingIds::get), existing)
    }

    /** Where a new line goes among the old ones: refused as a repeat or as old news, or accepted, replacing what it corrects. */
    private fun place(
        kind: MemoryKind,
        key: String,
        text: String,
        values: Map<String, MemoryValue>,
        span: IntRange,
        saidAt: Instant,
        corrects: String?,
        existing: List<MemoryLine>,
    ): Verdict {
        val sameKey = existing.filter { it.kind == kind && it.key == key }
        if (existing.any { it.kind == kind && it.text.tidy().equals(unmask(text, values), ignoreCase = true) }) {
            return Verdict.Reject(Rejection.DUPLICATE)
        }
        val replaced = (sameKey + existing.filter { it.id == corrects && it.kind == kind }).distinctBy { it.id }
        if (replaced.any { saidAt < it.createdAt }) return Verdict.Reject(Rejection.OLDER)
        val status = if (kind == MemoryKind.GOAL) MemoryStatus.PROPOSED else MemoryStatus.ACTIVE
        return Verdict.Accept(kind, key, text, values, status, span.first, span.last + 1, replaced.map { it.id })
    }

    /** The claim must be in the quote: its subject, its names and numbers, and at least half of its other words. */
    private fun grounded(kind: MemoryKind, candidate: MemoryCandidate, text: String, quote: String): Boolean {
        val inQuote = PLACEHOLDER.findAll(quote).map { it.value }.toSet()
        if (PLACEHOLDER.findAll(text).any { it.value !in inQuote }) return false
        val quoteNumbers = NUMBER.findAll(PLACEHOLDER.replace(quote, " ")).map { it.value.replace(",", "") }.toSet()
        if (NUMBER.findAll(PLACEHOLDER.replace(text, " ")).any { it.value.replace(",", "") !in quoteNumbers }) return false

        val subject = candidate.key.tidy()
        val subjectSaid = when {
            kind == MemoryKind.PERSON -> subject in inQuote && subject in text
            kind == MemoryKind.PREFERENCE && subject in PREFERENCE_SLOTS -> PREFERENCE_CUES.containsMatchIn(quote)
            else -> words(subject).let { w -> w.isNotEmpty() && w.all { said(it, words(quote)) } }
        }
        if (!subjectSaid) return false
        val claims = words(PLACEHOLDER.replace(text, " ")).filter { it !in FILLER }
        val quoted = words(quote)
        return claims.isEmpty() || claims.count { said(it, quoted) } * 2 >= claims.size
    }

    private fun words(text: String): List<String> = WORD.findAll(text.lowercase()).map { it.value }.toList()

    /** The same word, or one that starts the same way ("splits" for "split", "dinners" for "dinner"). */
    private fun said(word: String, quoted: List<String>): Boolean =
        quoted.any { q -> q == word || (word.length >= STEM && q.length >= STEM && (q.startsWith(word.take(STEM)))) }

    private fun key(kind: MemoryKind, candidate: MemoryCandidate, values: Map<String, MemoryValue>): String? {
        val raw = candidate.key.tidy()
        if (kind != MemoryKind.PERSON) return raw.lowercase().takeIf { it.isNotEmpty() }
        // Two people with one name are told apart by how the user knows them (AL-66).
        val name = values[raw.removeSurrounding("{", "}")]?.text ?: return null
        return "${name.lowercase()}:${candidate.relation?.tidy()?.lowercase().orEmpty()}"
    }

    /**
     * The quote's place in the real message. Its placeholders stand for words that read differently there, so the text between them is
     * found in order; the span runs from the first piece to the last.
     */
    private fun locate(quote: String, original: String): IntRange? {
        val pieces = quote.split(PLACEHOLDER).map { it.trim() }.filter { piece -> piece.any { it.isLetterOrDigit() } }
        if (pieces.isEmpty()) return null
        var from = 0
        var start = -1
        var end = 0
        for (piece in pieces) {
            val pattern = Regex(piece.split(' ').joinToString("""\s+""") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
            val hit = pattern.find(original, from) ?: return null
            if (start < 0) start = hit.range.first
            end = hit.range.last
            from = hit.range.last + 1
        }
        return start..end
    }

    private fun sentence(message: String, span: IntRange): String {
        val breaks = charArrayOf('.', '!', '?', '।', '\n')
        val start = message.lastIndexOfAny(breaks, span.first) + 1
        val end = message.indexOfAny(breaks, span.last).let { if (it < 0) message.length else it }
        return message.substring(start.coerceAtMost(span.first), end.coerceAtLeast(span.last + 1))
    }

    private fun String.tidy() = replace(SPACES, " ").trim()
}
