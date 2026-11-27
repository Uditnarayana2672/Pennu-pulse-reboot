package app.pennypulse.core.ai.prepare

import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.AmountCandidate
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.DateCandidate
import app.pennypulse.domain.ai.DaypartCandidate
import app.pennypulse.domain.ai.EntryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.ai.PendingAsk
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.TimeCandidate
import app.pennypulse.domain.ai.Word
import app.pennypulse.domain.ai.WorkflowOption
import java.time.LocalDate

/** A workflow as the shortlist sees it: its id and its example questions in every language (LLD 21 §10.2). */
data class WorkflowCard(val id: String, val examples: List<String>)

/** What the phone knows when a message arrives. Lists are read by the caller (part E) from the repositories. */
data class PrepareRequest(
    val text: String,
    val language: Language,
    val today: LocalDate,
    val categories: List<CategoryOption> = emptyList(),
    val accounts: List<AccountOption> = emptyList(),
    val learned: List<LearnedHint> = emptyList(),
    val recentEntries: List<EntryOption> = emptyList(),
    val workflows: List<WorkflowCard> = emptyList(),
    val pendingAsk: PendingAsk? = null,
    val locked: Boolean = false,
)

/**
 * Prepares one message for whichever model understands it (LLD 21 §4, P13 part D): words, amount, date and time candidates with ids
 * (a1, d1, t1), and the option lists: the user's categories and accounts, the learned words that appear in the message (at most 20),
 * the last entries (at most 5) and the workflow shortlist (at most 8, by word overlap with the examples, §10.2).
 */
object Preparer {
    const val MAX_LEARNED = 20
    const val MAX_RECENT = 5
    const val MAX_WORKFLOWS = 8

    fun prepare(req: PrepareRequest): PreparedInput {
        val words = Tokeniser.words(req.text)
        val found = AmountNormaliser.find(words, req.language)
        // "around 1" is a time only when another number is the amount ("yesterday around 1, lunch 180"); alone it stays ₹1.
        val foundTimes = DateNormaliser.times(words).filter { t ->
            !t.bare || found.any { f -> f.words.none { it in t.words } && !f.computed }
        }
        val timeWords = foundTimes.flatMap { it.words }.toSet()
        // "9 pm", "raat 9 baje": the 9 is a time, not an amount.
        val amounts = found.filterNot { f -> f.words.any { it in timeWords } }.mapIndexed { i, f ->
            AmountCandidate("a${i + 1}", f.value, f.words, computed = f.computed, strong = f.strong)
        }
        val dates = DateNormaliser.dates(words, req.today).mapIndexed { i, d -> DateCandidate("d${i + 1}", d.value, d.words, d.tense) }
        val times = foundTimes.mapIndexed { i, t -> TimeCandidate("t${i + 1}", t.value, t.words, approx = t.approx) }
        val keys = words.map { NumberWords.key(it.text) }.toSet()
        return PreparedInput(
            text = req.text,
            language = req.language,
            words = words,
            today = req.today,
            amounts = amounts,
            dates = dates,
            times = times,
            categories = req.categories,
            accounts = req.accounts,
            learned = req.learned.filter { NumberWords.key(it.word) in keys }.take(MAX_LEARNED),
            recentEntries = req.recentEntries.take(MAX_RECENT),
            workflows = shortlist(words, req.workflows),
            pendingAsk = req.pendingAsk,
            locked = req.locked,
            dateRanges = DateRanges.find(words, req.today),
            dayparts = DateNormaliser.dayparts(words).map { DaypartCandidate(it.daypart, it.words) },
            justNow = DateNormaliser.justNow(words),
        )
    }

    /** The workflows whose examples share the most words with the message (LLD 21 §10.2); ties keep the config's order. */
    fun shortlist(
        words: List<Word>,
        workflows: List<WorkflowCard>,
    ): List<WorkflowOption> {
        val asked = words.map { NumberWords.key(it.text) }.filter { it.length > 1 && it !in STOP }.toSet()
        if (asked.isEmpty()) return emptyList()
        return workflows
            .map { w -> w to w.examples.maxOfOrNull { ex -> Tokeniser.words(ex).count { NumberWords.key(it.text) in asked } }.orZero() }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(MAX_WORKFLOWS)
            .map { (w, _) -> WorkflowOption(w.id, w.examples) }
    }

    private fun Int?.orZero() = this ?: 0

    /** Words too common to say which question it is. */
    private val STOP = setOf(
        "the", "a", "an", "is", "am", "are", "i", "my", "me", "on", "in", "of", "to", "for", "and", "what", "how", "did", "do", "this",
        "that", "it", "much", "ka", "ki", "ke", "hai", "pe", "par", "me", "mein", "kya", "se", "ko", "to", "का", "की", "के", "है", "में",
        "पर", "से", "को", "क्या",
    )
}
