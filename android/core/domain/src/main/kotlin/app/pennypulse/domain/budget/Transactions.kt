package app.pennypulse.domain.budget

import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.behaviour.StoredTime
import app.pennypulse.domain.behaviour.TimeChange
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.money.Money
import java.time.LocalDate

// Moved from :core:data (P8 part B, S1-C4): what the logger sends and gets back.

/** Everything the + page collects for one save. [id] is the client-generated UUID that makes the save idempotent (C-30). */
data class TransactionDraft(
    val id: String,
    val mode: AddMode,
    val amount: Money,
    val categoryId: String? = null,
    /** "Paid from" for an expense, "Into" for income. Optional (C-28). */
    val accountId: String? = null,
    val fromAccountId: String? = null,
    val toAccountId: String? = null,
    /** Null means today. */
    val date: LocalDate? = null,
    val note: String? = null,
    val entryDurationMs: Int? = null,
    val editedBeforeSave: Boolean = false,
    /** Where the save came from; `log_transaction` sets it from the action context. Carried on the saved event (LLD 03 §4). */
    val channel: Channel = Channel.MANUAL,
    /** Mistake-check patterns the user answered "It's right" for; stored with the row in the same transaction (LLD 06 §3). */
    val mistakeSuppressions: List<String> = emptyList(),
    /** Time words the user said ("around 1", "just paid"); null when none (LLD 23 §4.1). */
    val time: StatedTime? = null,
    /** A part-of-day word the user said ("lunch", "raat ko"). */
    val daypart: Daypart? = null,
    /** The category is a model's guess nobody confirmed: the entry shows under Records → To review. */
    val categoryGuessed: Boolean = false,
    /** Penny read this out of a daily note or a bank message; Records shows which. Null for everything typed or spoken into a form. */
    val origin: EntryOrigin? = null,
    /** Who a bank message says the money went to or came from, stored as the entry's merchant. */
    val counterparty: String? = null,
    /** The bank's reference (or a hash standing in for it), so one message is never logged twice. */
    val externalRef: String? = null,
)

/**
 * Where an entry was read from. [stored] is kept in the entry's metadata; [entryMethod] is the column's value, which the database
 * limits to its own list, so the two differ.
 */
enum class EntryOrigin(val stored: String, val entryMethod: String) {
    NOTE("note", "nl_text"),
    SMS("sms", "inbox_accept"),
    ;

    companion object {
        fun parse(stored: String?): EntryOrigin? = entries.firstOrNull { it.stored == stored }
    }
}

/** What the toast after saving needs (S-AD-14). [remaining] is null when the category has no limit in that period. */
data class SaveSummary(
    val mode: AddMode,
    val amount: Money,
    val categoryName: String?,
    val accountName: String?,
    val toAccountName: String?,
    val remaining: Money?,
    val streak: Int,
    /** True when this id had already been saved: nothing was written the second time. */
    val duplicate: Boolean,
)

/**
 * What an edit in the logger can change (S-RE-8, P7). For a transfer [categoryId] and [accountId] do not apply; [amount], [date],
 * [note] apply to both legs (C-25) and [fromAccountId] / [toAccountId] re-point them. The bucket is not chosen: it follows the
 * category (see the data layer's TransactionRepository.edit). Merchant, why and instrument are no longer captured and an edit leaves them alone.
 */
data class TxnEdit(
    val amount: Money,
    val categoryId: String?,
    val date: LocalDate,
    val note: String?,
    val accountId: String?,
    val fromAccountId: String? = null,
    val toAccountId: String? = null,
    /** As [TransactionDraft.mistakeSuppressions]. */
    val mistakeSuppressions: List<String> = emptyList(),
    /** As [TransactionDraft.channel]; `edit_transaction` sets it. */
    val channel: Channel = Channel.MANUAL,
    /** The time line's edit: keep, a time the user picked (authoritative), or "time unknown" (LLD 23 §4.1). */
    val time: TimeChange = TimeChange.Keep,
)

/** A stored transaction as the logger opens it in edit mode (P7 §0.2.1). For a transfer, [from] and [to] are the two legs' accounts. */
data class TxnPrefill(
    val id: String,
    val mode: AddMode,
    val amount: Money,
    val categoryId: String?,
    val accountId: String?,
    val fromAccountId: String?,
    val toAccountId: String?,
    val date: LocalDate,
    val note: String?,
    /** What the edit screen's time line shows (LLD 23 §4.1). */
    val time: StoredTime = StoredTime.UNKNOWN,
)

/**
 * Why a save or edit was refused (P8 part B, S1-C5). The data layer raises these; the screen turns the key into today's exact text.
 * The amount, category and account checks the logger already makes (AddRules) catch most of these first.
 */
enum class TransactionProblem(val key: String) {
    AMOUNT_RANGE("txn_amount_range"),
    FUTURE_DATE("txn_future_date"),
    TOO_OLD("txn_too_old"),
    NOT_FOUND("txn_not_found"),
    TWO_ACCOUNTS("txn_two_accounts"),
    PICK_CATEGORY("txn_pick_category"),
    CATEGORY_GONE("txn_category_gone"),
    CATEGORY_ARCHIVED("txn_category_archived"),
    PICK_INCOME_CATEGORY("txn_pick_income_category"),
    PICK_EXPENSE_CATEGORY("txn_pick_expense_category"),
    ACCOUNT_UNAVAILABLE("txn_account_unavailable"),
    ;

    companion object {
        /** The key a [app.pennypulse.domain.result.PennyError.Validation] carries for a transaction rule, under [FIELD]. */
        const val FIELD = "transaction"

        fun fromKey(key: String?): TransactionProblem? = entries.firstOrNull { it.key == key }
    }
}
