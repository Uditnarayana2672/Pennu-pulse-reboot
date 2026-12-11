package app.pennypulse.core.ai.response

/**
 * Guards v2 (LLD 24 §21.11): repair, don't discard. The number, claim and advice guards each mark the sentences they reject. A rejected
 * sentence is regenerated once (the same request id, so it is not counted again) or dropped. Advice sentences are dropped at once.
 * A lead that contradicts the engine's verdict, or more than [MAX_DROPPED_SHARE] of the sentences dropped, sends the whole answer to the
 * [ShapeRenderer]: the template version of the same shape.
 */
class SentenceRepair(private val guards: List<SentenceGuard>, private val verdict: (lead: String) -> Boolean = { true }) {
    /** Why a sentence failed, and whether it can be fixed by writing it again. */
    data class Failure(val sentence: String, val reason: String, val repairable: Boolean)

    sealed interface Result {
        /** [text] is the answer with failing sentences replaced or dropped; [dropped] and [regenerated] are counts for the trace. */
        data class Text(val text: String, val dropped: Int, val regenerated: Int) : Result

        data class Template(val reason: String) : Result
    }

    suspend fun repair(
        text: String,
        regenerate: suspend (List<Failure>) -> List<String>?,
    ): Result {
        val lines = text.lines().map { splitLine(it) }
        val all = lines.flatMap { it.second }
        if (all.isEmpty()) return Result.Template("empty")
        val lead = StyleLint.lead(text)
        if (lead.isNotEmpty() && !verdict(lead)) return Result.Template("verdict")
        var failures = all.mapNotNull(::failure)
        if (failures.isEmpty()) return Result.Text(text, 0, 0)

        val advice = failures.filter { !it.repairable }.map { it.sentence }.toSet()
        var replaced = emptyMap<String, String>()
        val fixable = failures.filter { it.repairable }
        if (fixable.isNotEmpty()) {
            val fresh = regenerate(fixable)
            if (fresh != null && fresh.size == fixable.size) {
                replaced = fixable.map { it.sentence }.zip(fresh).filter { (_, new) -> failure(new) == null }.toMap()
            }
        }
        val dropped = failures.count { it.sentence in advice || it.sentence !in replaced }
        if (dropped * 100 > all.size * MAX_DROPPED_SHARE) return Result.Template("dropped")
        val rebuilt = lines.joinToString("\n") { (prefix, sentences) ->
            sentences.mapNotNull { s ->
                when {
                    s in advice -> null
                    s in replaced -> replaced.getValue(s)
                    failures.any { it.sentence == s } -> null
                    else -> s
                }
            }.let { kept -> if (kept.isEmpty() && sentences.isNotEmpty()) null else prefix + kept.joinToString(" ") }.orEmpty()
        }.replace(Regex("""\n{3,}"""), "\n\n").trim()
        failures = emptyList()
        return Result.Text(rebuilt, dropped, replaced.size)
    }

    private fun failure(sentence: String): Failure? {
        for (g in guards) {
            val reason = g.check(sentence) ?: continue
            return Failure(sentence, reason, g.repairable)
        }
        return null
    }

    /** A line's bullet marker, and its sentences. Empty lines stay empty. */
    private fun splitLine(line: String): Pair<String, List<String>> {
        val marker = Regex("""^\s*(?:[-•]\s+|#{1,3}\s+)?""").find(line)?.value.orEmpty()
        val body = line.removePrefix(marker).trim()
        return marker to if (body.isEmpty()) emptyList() else body.split(Regex("""(?<=[.!?।*])\s+(?=[\p{Lu}\p{Lo}*₹\{\d])""")).map { it.trim() }
    }

    companion object {
        /** More than this share of sentences dropped means the answer is no longer worth showing as written. */
        const val MAX_DROPPED_SHARE = 30
    }
}

/** One check on one sentence. [repairable] false means the sentence is dropped without a rewrite (advice). */
interface SentenceGuard {
    val repairable: Boolean get() = true

    /** Null when the sentence is fine, else a short reason handed back to the model. */
    fun check(sentence: String): String?
}
