package app.pennypulse.core.ai.memory

import app.pennypulse.core.ai.privacy.wordRegex
import app.pennypulse.domain.memory.AdviceEntry
import app.pennypulse.domain.memory.MemoryKind
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.memory.MemoryRules
import app.pennypulse.domain.memory.MemoryStatus
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.review.LearnedPreferences

/** What C4 takes for one question (LLD 22 §11.2). */
data class Recalled(val lines: List<MemoryLine> = emptyList(), val advice: List<AdviceEntry> = emptyList())

/** Memory as a chat uses it: what is relevant to a question, and what "forget" means. */
class MemoryBook(private val store: MemoryStore, private val learned: LearnedPreferences? = null) {
    /** The lines in force. A goal not yet kept isn't used or listed. */
    suspend fun active(): List<MemoryLine> = store.lines().filter { it.status == MemoryStatus.ACTIVE }

    /**
     * At most ten lines for this question: preferences always, then what its words or its playbooks ([tags]) point to, and the last
     * three pieces of advice. The lines taken are marked used, so the unused are the ones dropped at 40.
     */
    suspend fun recall(question: String, tags: Set<String>): Recalled {
        val lines = relevant(active(), question, tags)
        store.markUsed(lines.map { it.id })
        return Recalled(lines, store.advice().take(MemoryRules.CONTEXT_ADVICE))
    }

    /** "Forget Ravi": every line and learned word about [subject], deleted at once. Returns what went, as the user would read it. */
    suspend fun forget(subject: String): List<String> {
        val whole = wordRegex(subject)
        val lines = store.lines().filter { whole.containsMatchIn(it.text) || whole.matches(it.key.substringBefore(':')) }
        lines.forEach { store.remove(it.id) }
        val words = learned?.relevant(subject.lowercase().split(' ').toSet()).orEmpty().filter { it.word.equals(subject, ignoreCase = true) }
        words.forEach { learned?.remove(it.id) }
        return lines.map { it.text } + words.map { it.word }
    }

    companion object {
        private val PLANNING = setOf("can_i_spend", "safe_to_spend_today", "plan_budget")
        private const val ALWAYS = 3
        private const val NAMED = 2
        private const val LIKELY = 1

        internal fun relevant(lines: List<MemoryLine>, question: String, tags: Set<String>): List<MemoryLine> {
            fun said(word: String) = word.isNotBlank() && wordRegex(word).containsMatchIn(question)
            val planning = tags.any { it in PLANNING }
            return lines.map { line ->
                val subject = line.key.substringBefore(':')
                val score = when (line.kind) {
                    MemoryKind.PREFERENCE -> ALWAYS
                    MemoryKind.PERSON -> if (said(subject)) NAMED else 0
                    // The word itself, or what it was said to mean ("kapda" or "clothes").
                    MemoryKind.CATEGORY_MEANING -> if (said(subject) || line.text.split(' ').any { it.length > 3 && said(it) }) NAMED else 0
                    MemoryKind.ROUTINE, MemoryKind.GOAL -> if (said(subject)) {
                        NAMED
                    } else if (planning) {
                        LIKELY
                    } else {
                        0
                    }
                }
                line to score
            }.filter { it.second > 0 }.sortedByDescending { it.second }.take(MemoryRules.CONTEXT_LINES).map { it.first }
        }
    }
}
