package app.pennypulse.domain.review

import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

// Step 5 (LLD 07): every write that did not come from a person tapping a form waits here as a proposal until the user confirms.

/** Where a batch of proposals came from (LLD 07 §2). */
enum class ProposalOrigin(val stored: String) {
    VOICE("voice"),
    NL_TEXT("nl_text"),
    SMS("sms"),
    CAS("cas"),
    AGENT("agent"),
    ;

    companion object {
        fun parse(stored: String): ProposalOrigin = entries.first { it.stored == stored }
    }
}

/** The persisted states of LLD 07 §1; Building, Saving and Failed are moments, not rows. */
enum class BatchStatus(val stored: String) {
    OPEN("open"),
    CONFIRMED("confirmed"),
    UNDONE("undone"),
    ;

    companion object {
        fun parse(stored: String): BatchStatus = entries.first { it.stored == stored }
    }
}

enum class EntryField { AMOUNT, CATEGORY, ACCOUNT, DATE }

/** Why a field needs a look (LLD 07 §2). A field with no flag is fine. */
enum class FieldFlag(val stored: String) {
    /** Not said; never guessed (PP-D50). */
    EMPTY("empty"),

    /** Filled from a default or the last-used account. */
    GUESSED("guessed"),

    /** The mistake check thinks the amount looks wrong. */
    SUSPICIOUS("suspicious"),

    /** A category the user named that doesn't exist yet: created only on confirm. */
    NEW_CATEGORY("new_category"),
    ;

    companion object {
        fun parse(stored: String): FieldFlag? = entries.firstOrNull { it.stored == stored }
    }
}

/** A budget preview line: "[categoryName] will be [usedPercent]% used after this". */
data class BudgetPreview(val categoryName: String, val usedPercent: Int)

/**
 * One proposed `log_transaction` row. [id] becomes the transaction's id when saved, so confirming twice saves once (LLD 07 §4).
 * [newCategoryName] is set instead of [categoryId] for "New category: Pet care?". [edited] lists the fields the user changed by
 * hand: only those become learned preferences (PP-D44). [words] are the user's own words for this entry (from the transcript),
 * which the learned preferences key on.
 */
data class ProposedEntry(
    val id: String,
    val mode: AddMode,
    val amount: Money?,
    val categoryId: String?,
    val accountId: String?,
    val date: LocalDate?,
    val note: String?,
    val newCategoryName: String? = null,
    val words: String? = null,
    val flags: Map<EntryField, FieldFlag> = emptyMap(),
    val possibleDuplicate: Boolean = false,
    val preview: BudgetPreview? = null,
    val edited: Set<EntryField> = emptySet(),
) {
    /** A row the form must ask about before it can be saved. */
    val isComplete: Boolean get() = amount != null && (categoryId != null || newCategoryName != null)
}

data class ProposalBatch(
    val id: String,
    val origin: ProposalOrigin,
    val status: BatchStatus,
    /** What the user said, shown above the form; cleared when the batch closes and never backed up (FC-50). */
    val transcript: String?,
    val createdAt: Instant,
    val entries: List<ProposedEntry>,
)

/** Why a saved row still shows under Records → To review (LLD 07 §6). */
enum class ReviewReason(val stored: String) {
    CATEGORY_GUESSED("category_guessed"),
    POSSIBLE_DUPLICATE("possible_duplicate"),
    SMS_AUTO_ASSIGNED("sms_auto_assigned"),
    LOCKED_QUICK_ADD("locked_quick_add"),
    ;

    companion object {
        fun parse(stored: String): ReviewReason? = entries.firstOrNull { it.stored == stored }
    }
}

enum class PreferenceKind(val stored: String) {
    WORD_TO_CATEGORY("word_to_category"),
    WORD_TO_ACCOUNT("word_to_account"),
    ;

    companion object {
        fun parse(stored: String): PreferenceKind = entries.first { it.stored == stored }
    }
}

/** "rapido" → Transport: learned only from an explicit edit in review (LLD 07 §5). */
data class LearnedPreference(val id: String, val kind: PreferenceKind, val word: String, val valueId: String, val confirmations: Int)

/** Port: proposal batches on the phone (`proposal_batch`, `proposal`). Never in the backup. */
interface ProposalStore {
    fun observeOpen(): Flow<List<ProposalBatch>>

    fun observe(batchId: String): Flow<ProposalBatch?>

    suspend fun get(batchId: String): ProposalBatch?

    suspend fun insert(batch: ProposalBatch)

    suspend fun replaceEntries(
        batchId: String,
        entries: List<ProposedEntry>,
    )

    /** Closing a batch also clears its transcript (FC-50). */
    suspend fun close(
        batchId: String,
        status: BatchStatus,
    )

    /** A discarded voice or chat batch is deleted at once, transcript included (LLD 07 §1). */
    suspend fun delete(batchId: String)
}

/** Port: the user's learned preferences (`learned_preference`). */
interface LearnedPreferences {
    fun observeAll(): Flow<List<LearnedPreference>>

    /** The preferences whose word appears in [words], most confirmed first, at most [limit] (LLD 07 §5: 20 go to the model). */
    suspend fun relevant(
        words: Set<String>,
        limit: Int = 20,
    ): List<LearnedPreference>

    /** Adds one confirmation; a different value for the same word replaces the old one (FC-49). */
    suspend fun record(
        kind: PreferenceKind,
        word: String,
        valueId: String,
    )

    suspend fun remove(id: String)

    suspend fun clear()
}

/** Port: saved rows that still deserve a look (`txn_review`). Editing and saving a row clears its mark. */
interface ReviewMarks {
    /** Live (not deleted) marked rows, by transaction id. */
    fun observe(): Flow<Map<String, ReviewReason>>

    suspend fun mark(
        txnId: String,
        reason: ReviewReason,
    )

    suspend fun clear(txnId: String)
}

/** Port: run [block] as one database transaction; an [PennyResult.Err] from it rolls everything back. */
interface AtomicWrites {
    suspend fun <T> run(block: suspend () -> PennyResult<T>): PennyResult<T>
}

data class ReviewCategory(val id: String, val name: String, val isIncome: Boolean, val archived: Boolean)

data class ReviewAccount(val id: String, val archived: Boolean)

/** A category's limit (carried-in included) and what is spent in the period holding the asked date. */
data class LimitUse(val categoryName: String, val limitMinor: Long, val spentMinor: Long)

/** Port: what validation reads (LLD 07 §3). Plain reads only. */
interface ReviewFacts {
    suspend fun categories(): List<ReviewCategory>

    suspend fun accounts(): List<ReviewAccount>

    /** A live entry with the same amount (and category, when known) on or after [since]: a possible duplicate (FC-48). */
    suspend fun similarSince(
        amount: Money,
        categoryId: String?,
        since: LocalDate,
    ): Boolean

    /** Null when the category has no limit in that date's period. */
    suspend fun categoryUse(
        categoryId: String,
        on: LocalDate,
    ): LimitUse?
}

/** Port: the mistake check's verdict for one expense row (adapted from the pre-save check in :app). */
fun interface SuspiciousAmount {
    suspend fun isSuspicious(
        amount: Money,
        categoryId: String,
        note: String?,
    ): Boolean
}
