package app.pennypulse.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.review.ChoiceProposal
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.Proposal

/**
 * The one row contract of the review form (PP-D103 R5): turns any [Proposal] into a [ReviewRowUi], with what the user typed but has
 * not saved yet ([typedAmounts], [typedNotes], by row id). Shared by the voice result form and the chat thread so the two always
 * show a row the same way.
 */
object ReviewRows {
    /** The row's amount now: what was typed (an expression such as "120+30" works, like the logger), else the proposal's. */
    fun amountOf(
        proposal: Proposal,
        typedAmounts: Map<String, String>,
    ): Money? {
        val text = typedAmounts[proposal.id] ?: return proposedAmount(proposal)
        return (ExpressionEvaluator.evaluate(text) as? ExpressionResult.Ok)?.amount?.takeIf { it.minor > 0 }
    }

    fun isReady(
        proposal: Proposal,
        typedAmounts: Map<String, String>,
    ): Boolean =
        when (proposal) {
            is Proposal.Log -> amountOf(proposal, typedAmounts) != null && (proposal.categoryId != null || proposal.newCategoryName != null)
            is Proposal.SetLimit -> amountOf(proposal, typedAmounts) != null && (proposal.categoryId != null || proposal.newCategoryName != null)
            else -> proposal.isComplete
        }

    fun row(
        proposal: Proposal,
        typedAmounts: Map<String, String>,
        typedNotes: Map<String, String>,
        categories: Map<String, Category>,
        accountNames: Map<String, String>,
    ): ReviewRowUi =
        when (proposal) {
            is Proposal.Log -> logRow(proposal, typedAmounts, typedNotes, categories, accountNames)
            is Proposal.CreateCategory ->
                ReviewRowUi(
                    proposal.id,
                    "",
                    kind = ReviewRowKind.NEW_CATEGORY,
                    categoryLabel = proposal.name,
                    newCategory = true,
                    income = proposal.income,
                    debt = proposal.debt?.let { debtSummary(it, proposal.debtProblems) },
                )
            is Proposal.SetLimit -> {
                val category = proposal.categoryId?.let(categories::get)
                ReviewRowUi(
                    id = proposal.id,
                    amountText = amountText(proposal, typedAmounts),
                    amountAttention = if (amountOf(proposal, typedAmounts) == null) AmountAttention.EMPTY else AmountAttention.NONE,
                    kind = ReviewRowKind.LIMIT,
                    categoryLabel = category?.label ?: proposal.newCategoryName,
                    categoryIcon = category?.icon,
                    newCategory = category == null && proposal.newCategoryName != null,
                )
            }
            is Proposal.CopyBudgets -> ReviewRowUi(proposal.id, "", kind = ReviewRowKind.COPY_BUDGETS)
            is Proposal.CreateAccount ->
                ReviewRowUi(proposal.id, amountText(proposal, typedAmounts), kind = ReviewRowKind.NEW_ACCOUNT, title = proposal.name)
            is Proposal.EditEntry -> {
                val category = proposal.after.categoryId?.let(categories::get)
                ReviewRowUi(
                    id = proposal.id,
                    amountText = amountText(proposal, typedAmounts),
                    kind = ReviewRowKind.EDIT,
                    categoryLabel = category?.label,
                    categoryIcon = category?.icon,
                    accountLabel = proposal.after.accountId?.let(accountNames::get),
                    note = proposal.after.note.orEmpty(),
                    detail = Keypad.minorToPlain(proposal.before.amount.minor),
                )
            }
            is ChoiceProposal -> ReviewRowUi(proposal.id, "", kind = ReviewRowKind.CHOICE, title = proposal.title)
            is Proposal.SettingChange -> ReviewRowUi(proposal.id, "", kind = ReviewRowKind.SETTING, title = proposal.key, detail = proposal.value)
        }

    private fun logRow(
        entry: Proposal.Log,
        typedAmounts: Map<String, String>,
        typedNotes: Map<String, String>,
        categories: Map<String, Category>,
        accountNames: Map<String, String>,
    ): ReviewRowUi {
        val category = entry.categoryId?.let(categories::get)
        val attention = when {
            amountOf(entry, typedAmounts) == null -> AmountAttention.EMPTY
            entry.flags[EntryField.AMOUNT] == FieldFlag.SUSPICIOUS && entry.id !in typedAmounts -> AmountAttention.SUSPICIOUS
            else -> AmountAttention.NONE
        }
        return ReviewRowUi(
            id = entry.id,
            amountText = amountText(entry, typedAmounts),
            amountAttention = attention,
            categoryLabel = category?.label ?: entry.newCategoryName,
            categoryIcon = category?.icon,
            newCategory = category == null && entry.newCategoryName != null,
            income = entry.mode == AddMode.INCOME,
            accountLabel = entry.accountId?.let(accountNames::get),
            accountGuessed = entry.flags[EntryField.ACCOUNT] == FieldFlag.GUESSED,
            note = typedNotes[entry.id] ?: entry.note.orEmpty(),
            preview = entry.preview?.let { it.categoryName to it.usedPercent },
            possibleDuplicate = entry.possibleDuplicate,
            time = entry.time,
            daypart = entry.daypart,
        )
    }

    private fun proposedAmount(proposal: Proposal): Money? =
        when (proposal) {
            is Proposal.Log -> proposal.amount
            is Proposal.SetLimit -> proposal.amount
            is Proposal.CreateAccount -> proposal.opening
            is Proposal.EditEntry -> proposal.after.amount
            is Proposal.CreateCategory, is Proposal.CopyBudgets, is Proposal.SettingChange, is ChoiceProposal -> null
        }

    private fun debtSummary(
        draft: DebtDraft,
        problems: List<DebtProblem>,
    ): DebtSummary {
        val amount = (ExpressionEvaluator.evaluate(draft.amount) as? ExpressionResult.Ok)?.amount?.takeIf { it.minor > 0 }
        return DebtSummary(
            type = draft.type,
            amount = amount?.let(MoneyFormatter::format),
            emisLeft = draft.emisLeft.trim().takeIf { draft.type == DebtType.EMI && it.isNotEmpty() },
            dueOn = draft.dueOn?.let(DateLabels::dayMonth),
            counterparty = draft.counterparty.trim().takeIf { draft.type != DebtType.EMI && it.isNotEmpty() },
            problems = problems,
        )
    }

    private fun amountText(
        proposal: Proposal,
        typedAmounts: Map<String, String>,
    ): String = typedAmounts[proposal.id] ?: proposedAmount(proposal)?.let { Keypad.minorToPlain(it.minor) }.orEmpty()

    /** Keeps digits and one decimal point's worth of characters, like the amount keypad. */
    fun cleanAmount(text: String): String = text.filter { it.isDigit() || it == '.' }
}

/** One choice in [ChoicePicker]: a category or an account; a null [id] is "No account". */
data class PickChoice(val id: String?, val name: String, val icon: String?)

/** The review form's category and account pickers: the dialog pattern with pick rows (THEME.md §5). */
@Composable
fun ChoicePicker(
    title: String,
    choices: List<PickChoice>,
    selectedName: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    PennyDialog(title, onDismiss) {
        DialogHeader(title, onDismiss)
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s7)) {
            choices.forEach { choice ->
                PickRow(choice.name, choice.name == selectedName, { onPick(choice.id) }) {
                    IconTile(
                        if (choice.icon == null) "minus" else "",
                        size = 28.dp,
                        radius = PennyTheme.radii.r8,
                        glyphSize = 14.dp,
                        content = choice.icon?.let { icon -> { TokenIcon(icon, size = 14.dp) } },
                    )
                }
            }
        }
    }
}
