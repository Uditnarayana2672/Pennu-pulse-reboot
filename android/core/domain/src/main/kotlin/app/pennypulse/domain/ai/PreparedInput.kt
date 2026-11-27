package app.pennypulse.domain.ai

import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/**
 * Port (LLD 21 §5.6, H11): turns one prepared message into an [Understanding]. The cloud adapter (P13 part E) and the local adapter
 * (part I) implement it; the harness only ever sees this. An adapter that cannot answer returns an error, never a guess.
 */
fun interface Understander {
    suspend fun understand(input: PreparedInput): PennyResult<Understanding>
}

/** Wave 1 languages (PP-D96). The stored value is the language code used by config and the content library. */
enum class Language(val stored: String) {
    EN("en"),
    HINGLISH("hinglish"),
    HI("hi"),
    ;

    companion object {
        fun parse(stored: String): Language? = entries.firstOrNull { it.stored == stored }
    }
}

/**
 * One message after code has prepared it (LLD 21 §4): the same for every model. Amounts, dates and times are found once, by code,
 * and a model may only pick them by id. Lists hold what the user has on this phone; the cloud adapter shapes them through the
 * privacy floor before anything leaves (LLD 09).
 */
data class PreparedInput(
    val text: String,
    val language: Language,
    val words: List<Word>,
    val today: LocalDate,
    val amounts: List<AmountCandidate> = emptyList(),
    val dates: List<DateCandidate> = emptyList(),
    val times: List<TimeCandidate> = emptyList(),
    val categories: List<CategoryOption> = emptyList(),
    val accounts: List<AccountOption> = emptyList(),
    val learned: List<LearnedHint> = emptyList(),
    val recentEntries: List<EntryOption> = emptyList(),
    val workflows: List<WorkflowOption> = emptyList(),
    val pendingAsk: PendingAsk? = null,
    val locked: Boolean = false,
    val dateRanges: List<DateRangeCandidate> = emptyList(),
    /** Part-of-day words ("lunch", "raat ko") for the payment's time evidence (LLD 23 §4.1). */
    val dayparts: List<DaypartCandidate> = emptyList(),
    /** "just paid", "abhi": the payment happened as the user speaks (word ranges). */
    val justNow: List<IntRange> = emptyList(),
)

/** A word of the message and its character span in [PreparedInput.text] (end exclusive). */
data class Word(val text: String, val start: Int, val end: Int)

/**
 * An amount code found ([words] it came from) or computed ([computed]: 2×150, a remainder). [strong] when ₹, rs or rupees is written
 * next to it, so "5 eggs 40 rupees" tells the 40 from the count (FC-127).
 */
data class AmountCandidate(val id: String, val value: Money, val words: IntRange, val computed: Boolean = false, val strong: Boolean = false)

enum class Tense { PAST, FUTURE, UNKNOWN }

/** "kal" is yesterday or tomorrow by tense ([tense]); FC-143. */
data class DateCandidate(val id: String, val value: LocalDate, val words: IntRange, val tense: Tense = Tense.UNKNOWN)

enum class BudgetDate { THIS, LAST }

/** An inclusive calendar range, a weekday pattern, or a budget period resolved against the ledger on the phone. */
data class DateRangeCandidate(
    val id: String,
    val words: IntRange,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val period: BudgetDate? = null,
)

/** [approx] for "around 1", "lagbhag 1 baje". */
data class TimeCandidate(val id: String, val value: LocalTime, val words: IntRange, val approx: Boolean = false)

data class DaypartCandidate(val daypart: Daypart, val words: IntRange)

/** [archived] categories are offered only so the validator can say "restore or pick another" (LLD 21 §5.5). */
data class CategoryOption(val id: String, val name: String, val income: Boolean, val archived: Boolean = false)

/** [name] never leaves the phone: the cloud sees a placeholder (LLD 09). */
data class AccountOption(val id: String, val name: String, val isDefault: Boolean)

/** "rapido" → Transport, from the user's own edits (LLD 07 §5). [targetId] is a category or account id. */
data class LearnedHint(val word: String, val targetId: String)

/** A saved entry an edit or delete may mean ("the last one", "yesterday's petrol"). */
data class EntryOption(val id: String, val amount: Money, val categoryId: String?, val date: LocalDate, val note: String?)

/** A shortlisted workflow (LLD 21 §10.2) with its example questions in the user's language. */
data class WorkflowOption(val id: String, val examples: List<String>)

/** Penny's open question, so a reply can be read as its answer (LLD 21 §9.2). [asked] counts the asks so far (at most two). */
data class PendingAsk(
    val template: AskTemplate,
    val proposalId: String,
    val candidateIds: List<String>,
    val asked: Int,
    val agentKind: String? = null,
    val question: String? = null,
)
