package app.pennypulse.domain.review

import app.pennypulse.domain.behaviour.BehaviourLabel
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.LinkRequest
import app.pennypulse.domain.behaviour.SpendPreference
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import java.time.LocalDate

/**
 * One row of a proposal batch (LLD 07, PP-D103 R5): something a model or a channel proposed and the user has not saved yet. Each
 * case names the one action it becomes on Save ([actionName]); the `proposal` table stores that name and the row's input as JSON,
 * so a new case needs no Room change. Every value is chosen from the phone's own lists or typed by the user, never written by a
 * model (App computes, AI explains).
 *
 * [id] is the idempotency key: for [Log] it becomes the transaction's id, so confirming twice saves once (LLD 07 §4).
 * [words] are the user's own words for this row; learned preferences key on them (PP-D44).
 */
sealed interface Proposal {
    val id: String
    val words: String?
    val actionName: String

    /** The row can be saved as it stands; the form asks about the others. */
    val isComplete: Boolean

    /**
     * A `log_transaction` row. [newCategoryName] is set instead of [categoryId] for "New category: Pet care?". [edited] lists the
     * fields the user changed by hand: only those become learned preferences (PP-D44).
     */
    data class Log(
        override val id: String,
        val mode: AddMode,
        val amount: Money?,
        val categoryId: String?,
        val accountId: String?,
        val date: LocalDate?,
        val note: String?,
        val newCategoryName: String? = null,
        override val words: String? = null,
        val flags: Map<EntryField, FieldFlag> = emptyMap(),
        val possibleDuplicate: Boolean = false,
        val preview: BudgetPreview? = null,
        val edited: Set<EntryField> = emptySet(),
        /** Time words in this row's own words ("around 1", "just paid") or a time picked on the row (LLD 23 §4.1). */
        val time: StatedTime? = null,
        /** A part-of-day word in this row's words ("lunch"). */
        val daypart: Daypart? = null,
    ) : Proposal {
        override val actionName: String get() = ActionNames.LOG_TRANSACTION
        override val isComplete: Boolean get() = amount != null && (categoryId != null || newCategoryName != null)
    }

    /**
     * "add Gym": a category made on Save. [alreadyExists] marks "already there", a row that is skipped (AI-U06).
     * P18: [bucket] is the bucket said (null: the app's default); [debt] is what was said about a debt, in the same draft the category
     * form fills, so "EMIs left" becomes the last EMI month on the phone's clock only when it is read. [debtProblems] are what
     * [app.pennypulse.domain.debt.DebtValidator] found wrong; the row is not saved until there are none.
     */
    data class CreateCategory(
        override val id: String,
        val name: String,
        val income: Boolean,
        override val words: String? = null,
        val alreadyExists: Boolean = false,
        val bucket: Bucket? = null,
        val debt: DebtDraft? = null,
        val debtProblems: List<DebtProblem> = emptyList(),
    ) : Proposal {
        override val actionName: String get() = ActionNames.CREATE_CATEGORY
        override val isComplete: Boolean get() = name.isNotBlank() && !alreadyExists && debtProblems.isEmpty()
    }

    /** "food 8k": this period's limit for one category, an existing one or one this batch creates ([newCategoryName]). */
    data class SetLimit(
        override val id: String,
        val categoryId: String?,
        val amount: Money?,
        val newCategoryName: String? = null,
        override val words: String? = null,
        val flags: Map<EntryField, FieldFlag> = emptyMap(),
        /** The period the limit is for; null is the period holding today. A budget plan for next month names it (P16a part D). */
        val periodId: String? = null,
    ) : Proposal {
        override val actionName: String get() = ActionNames.SET_BUDGET
        override val isComplete: Boolean get() = amount != null && (categoryId != null || newCategoryName != null)
    }

    /** "rest same as last month": copies last period's limits; later [SetLimit] rows in the same batch override it (AI-U06). */
    data class CopyBudgets(override val id: String, override val words: String? = null, val periodId: String? = null) : Proposal {
        override val actionName: String get() = ActionNames.COPY_BUDGETS
        override val isComplete: Boolean get() = true
    }

    /** "add SBI savings with 50,000": [opening] is financial core; the form shows it, the cloud never sees it (LLD 09). */
    data class CreateAccount(override val id: String, val name: String, val type: String, val opening: Money?, override val words: String? = null) : Proposal {
        override val actionName: String get() = ActionNames.CREATE_ACCOUNT
        override val isComplete: Boolean get() = name.isNotBlank()
    }

    /** "make yesterday's petrol 450": [before] is the saved entry as it is, [after] what Save writes; the form shows old → new. */
    data class EditEntry(override val id: String, val txnId: String, val before: EntryValues, val after: EntryValues, override val words: String? = null) :
        Proposal {
        override val actionName: String get() = ActionNames.EDIT_TRANSACTION
        override val isComplete: Boolean get() = after.amount.minor > 0 && after != before
    }

    /**
     * A setting that needs a confirm card (LLD 21 §7.4): monthly income, salary date and the like. [key] and [value] are the ids of
     * the settings list; settings that apply at once with Undo never become a proposal.
     */
    data class SettingChange(override val id: String, val key: String, val value: String, override val words: String? = null) : Proposal {
        override val actionName: String get() = if (key == SALARY_DATE) ActionNames.CHANGE_SALARY_DATE else ActionNames.SET_PREFERENCE
        override val isComplete: Boolean get() = key.isNotBlank() && value.isNotBlank()

        companion object {
            const val SALARY_DATE = "salary_date"
        }
    }
}

/**
 * A choice about the user's spending, asked for in chat (P17 part G, LLD 23 §11.3). [title] is the row's whole sentence, written by the
 * phone in the user's language when the row is made. It saves nothing about money: no limit, entry or budget changes.
 */
sealed interface ChoiceProposal : Proposal {
    val title: String
    override val isComplete: Boolean get() = title.isNotBlank()

    /** "Food is something I can reduce", "keep it this month". */
    data class Preference(override val id: String, val preference: SpendPreference, override val title: String, override val words: String? = null) :
        ChoiceProposal {
        override val actionName: String get() = ActionNames.SET_SPEND_PREFERENCE
    }

    /** The name the user gave a habit or a one-off. */
    data class Label(override val id: String, val label: BehaviourLabel, override val title: String, override val words: String? = null) : ChoiceProposal {
        override val actionName: String get() = ActionNames.CONFIRM_LABEL
    }

    /** "Yes, that money came back for this payment" (part H). */
    data class Link(override val id: String, val link: LinkRequest, override val title: String, override val words: String? = null) : ChoiceProposal {
        override val actionName: String get() = ActionNames.CONFIRM_LINK
    }

    /** "Don't show this again". */
    data class Dismiss(
        override val id: String,
        val signature: String,
        override val title: String,
        override val words: String? = null,
        /** The finding type being hidden: a fixed word, for the dismissal counts. */
        val detector: String = "",
    ) : ChoiceProposal {
        override val actionName: String get() = ActionNames.DISMISS_FINDING
    }
}

/** The fields of a saved entry an edit by chat can change. */
data class EntryValues(val amount: Money, val categoryId: String?, val accountId: String?, val date: LocalDate, val note: String?)

/** The frozen action names a proposal can become (docs/formats/action-names.txt). Plain strings: :core:domain knows no actions. */
object ActionNames {
    const val LOG_TRANSACTION = "log_transaction"
    const val CREATE_CATEGORY = "create_category"
    const val SET_BUDGET = "set_budget"
    const val COPY_BUDGETS = "copy_budgets_from_last_month"
    const val CREATE_ACCOUNT = "create_account"
    const val EDIT_TRANSACTION = "edit_transaction"
    const val SET_PREFERENCE = "set_preference"
    const val CHANGE_SALARY_DATE = "change_salary_date"
    const val SET_SPEND_PREFERENCE = "set_spend_preference"
    const val CONFIRM_LABEL = "confirm_label"
    const val DISMISS_FINDING = "dismiss_finding"
    const val CONFIRM_LINK = "confirm_link"
}
