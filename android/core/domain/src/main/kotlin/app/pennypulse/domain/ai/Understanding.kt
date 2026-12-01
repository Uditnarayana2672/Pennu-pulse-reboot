package app.pennypulse.domain.ai

import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket

// LLD 21 §5 (H11): the one structure every model returns. The cloud adapter (step 7) and the local adapter (step 11) both produce
// it; the validator and everything after it never know which one ran. Every field is an id from a list the phone supplied or a
// word position in the user's text, never a number and never free text (App computes, AI explains; PP-D100).

/** What one message meant: ordered, non-overlapping [segments]. [modelId] names the adapter and model, for the trace only. */
data class Understanding(
    val segments: List<Segment>,
    val modelId: String,
    /** Per question name (for example "intent[0]", "amount[1]"), when the model gives one. The cloud gives none. */
    val confidence: Map<String, Confidence> = emptyMap(),
)

/** One part of a message: the words it covers (inclusive word indexes of [PreparedInput.words]), its intent and its fields. */
data class Segment(
    val words: IntRange,
    val intent: Intent,
    val fields: SegmentFields,
    /** Set when the money in this segment is unclear (H10, LLD 21 §9). */
    val ask: AskBack? = null,
)

/** The complete v1 intent list (LLD 21 §5.2). */
enum class Intent(val stored: String) {
    LOG("log"),
    SETUP("setup"),
    EDIT("edit"),
    DELETE("delete"),
    UNDO("undo"),
    QUESTION("question"),
    SETTING("setting"),
    NAVIGATE("navigate"),
    HELP("help"),
    LEARNED("learned"),
    ANSWER_TO_ASK("answer_to_ask"),
    CHITCHAT("chitchat"),
    NOT_A_LOG("not_a_log"),
    OUT_OF_SCOPE("out_of_scope"),
    UNCLEAR("unclear"),
    ;

    companion object {
        fun parse(stored: String): Intent? = entries.firstOrNull { it.stored == stored }
    }
}

/** A probability in thousandths (0..1000): :core:domain has no floating point. Thresholds come from config. */
@JvmInline
value class Confidence(val permille: Int) {
    init {
        require(permille in 0..MAX) { "confidence out of range" }
    }

    companion object {
        const val MAX = 1000
    }
}

/** The fields of a segment, one shape per intent family (LLD 21 §5.1). */
sealed interface SegmentFields {
    /** [Intent.LOG]: record an expense, income or transfer. */
    data class Log(
        val direction: Direction,
        val amount: AmountChoice,
        val category: CategoryChoice,
        val account: AccountChoice = AccountChoice.NotSaid,
        val toAccount: AccountChoice = AccountChoice.NotSaid,
        val date: DateChoice = DateChoice.NotSaid,
        val noteWords: List<Int> = emptyList(),
    ) : SegmentFields

    /** [Intent.SETUP]: categories, limits, accounts, income split. */
    data class Setup(
        val kind: SetupKind,
        val nameWords: IntRange? = null,
        val categoryId: String? = null,
        val amountId: String? = null,
        val accountType: String? = null,
        /** P18, [SetupKind.CREATE_CATEGORY] only: the bucket said (needs, wants or debt); null is not said. */
        val bucket: Bucket? = null,
        /** P18: a debt. [amountId] is then the monthly EMI (EMI) or the amount owed (borrowed, one-time). */
        val debtType: DebtType? = null,
        /** P18: the amount candidate that is the number of EMIs left ("14 left"); the phone reads it as a plain count. */
        val emisLeftId: String? = null,
        /** P18: the amount candidate that is the day of the month the EMI is paid. */
        val dueDayId: String? = null,
        /** P18: the date candidate a borrowed or one-time debt falls due. */
        val dueDateId: String? = null,
        /** P18: the user's own words naming who is owed ("Asha"), a span like [nameWords]; masked on the way out as a person. */
        val counterpartyWords: IntRange? = null,
    ) : SegmentFields

    /** [Intent.EDIT]: change one field of a saved entry. [value] is a candidate or option id for [field]. */
    data class Edit(val target: EntryTarget, val field: EditField, val value: String? = null, val noteWords: List<Int> = emptyList()) : SegmentFields

    /** [Intent.DELETE]: always ends in a confirm dialog (LLD 21 §7). */
    data class Delete(val kind: DeleteKind, val target: EntryTarget, val dateId: String? = null) : SegmentFields

    /** [Intent.UNDO], [Intent.CHITCHAT], [Intent.NOT_A_LOG], [Intent.UNCLEAR]: nothing to fill. */
    data object None : SegmentFields

    /**
     * [Intent.QUESTION]: a workflow from the phone's shortlist and its slots; [workflowId] null is "none fits". [reasoning] is the
     * only text a model may write here: the cloud's one-line reason, shown in the trace as returned and checked by the number guard.
     */
    data class Question(
        val workflowId: String?,
        val slots: Map<String, SlotValue> = emptyMap(),
        val simpleRead: Boolean = false,
        val reasoning: String? = null,
        val matchConfidence: Confidence? = null,
    ) : SegmentFields

    /** [Intent.SETTING]: a key from the settings list and one of its value ids (or a candidate id). */
    data class Setting(val key: String, val valueId: String) : SegmentFields

    /** [Intent.NAVIGATE]: a screen id, with optional period and category ids. */
    data class Navigate(val screenId: String, val periodId: String? = null, val categoryId: String? = null) : SegmentFields

    /** [Intent.HELP]: a help topic id. */
    data class Help(val topicId: String) : SegmentFields

    /** [Intent.LEARNED]: list, forget one ([itemId]) or forget all. */
    data class Learned(val action: LearnedAction, val itemId: String? = null) : SegmentFields

    /** [Intent.ANSWER_TO_ASK]: the reply to Penny's open ask-back. */
    data class AnswerToAsk(val reply: AskReply, val amountId: String? = null) : SegmentFields

    /** [Intent.OUT_OF_SCOPE]: which template refusal (LLD 21 §12.3). */
    data class OutOfScope(val kind: OutOfScopeKind) : SegmentFields
}

enum class Direction { EXPENSE, INCOME, TRANSFER }

sealed interface AmountChoice {
    data class Candidate(val id: String) : AmountChoice

    data object NoneSaid : AmountChoice

    data object NotPaid : AmountChoice
}

sealed interface CategoryChoice {
    data class Existing(val id: String) : CategoryChoice

    /** "New category" named with the user's own words (PP-D100); created only on Save. */
    data class New(val words: IntRange) : CategoryChoice

    data object NoneFits : CategoryChoice
}

sealed interface AccountChoice {
    data class Existing(val id: String) : AccountChoice

    /** The default or last-used account, marked as a guess in the form (FC-156). */
    data object NotSaid : AccountChoice
}

sealed interface DateChoice {
    data class Candidate(val id: String) : DateChoice

    /** Today on the local calendar (FC-192). */
    data object NotSaid : DateChoice
}

/** Which saved entry an edit or delete means. */
sealed interface EntryTarget {
    /** One of the recent entries or search hits the phone supplied. */
    data class Recent(val id: String) : EntryTarget

    data object Last : EntryTarget

    /** Words to search for ("yesterday's petrol"). */
    data class Search(val words: IntRange) : EntryTarget
}

sealed interface SlotValue {
    /** An id from the slot's option list: a period, category, account or amount candidate. */
    data class Id(val id: String) : SlotValue

    /** The user's words ([Words] slots such as "Ravi"). */
    data class Words(val words: IntRange) : SlotValue

    /** "and last month?": keep the last question's value (LLD 21 §8.11). */
    data object SameAsLast : SlotValue
}

enum class SetupKind { CREATE_CATEGORY, SET_LIMIT, COPY_LAST_MONTH, CREATE_ACCOUNT, SET_INCOME_SPLIT }

enum class EditField { AMOUNT, CATEGORY, ACCOUNT, DATE, NOTE }

enum class DeleteKind { ENTRY, CATEGORY, ACCOUNT, LIMIT }

enum class LearnedAction { LIST, FORGET_ONE, FORGET_ALL }

enum class OutOfScopeKind { ADVICE, MOVE_MONEY, NON_MONEY, OTHER_PERSON }

/** How the user answered an ask-back (LLD 21 §9.2). */
enum class AskReply { AMOUNT, PAID_AS_ASKED, NOT_PAID, DEFER, RESTATED }

/** A fixed ask-back question with one slot word copied from the user's text (H10). The text per language lives in config. */
data class AskBack(val template: AskTemplate, val slotWords: IntRange)

enum class AskTemplate {
    ASK_PAID_AMOUNT,
    ASK_WHICH_AMOUNT,
    ASK_MISSING_AMOUNT,
    ASK_DIRECTION,
    ASK_DID_PAY,
    ASK_UNIT_OR_TOTAL,
    ASK_WHICH_ENTRY,
}
