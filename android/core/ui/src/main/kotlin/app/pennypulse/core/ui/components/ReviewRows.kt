package app.pennypulse.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.money.ExpressionEvaluator
import app.pennypulse.domain.money.ExpressionResult
import app.pennypulse.domain.money.Keypad
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.review.EntryField
import app.pennypulse.domain.review.FieldFlag
import app.pennypulse.domain.review.ProposedEntry

/**
 * Turns proposed rows into [ReviewRowUi], with what the user typed but has not saved yet ([typedAmounts], [typedNotes], by row id).
 * Shared by the voice result form and the chat thread so the two always show a row the same way.
 */
object ReviewRows {
    /** The row's amount now: what was typed (an expression such as "120+30" works, like the logger), else the proposal's. */
    fun amountOf(
        entry: ProposedEntry,
        typedAmounts: Map<String, String>,
    ): Money? {
        val text = typedAmounts[entry.id] ?: return entry.amount
        return (ExpressionEvaluator.evaluate(text) as? ExpressionResult.Ok)?.amount?.takeIf { it.minor > 0 }
    }

    fun isReady(
        entry: ProposedEntry,
        typedAmounts: Map<String, String>,
    ): Boolean = amountOf(entry, typedAmounts) != null && (entry.categoryId != null || entry.newCategoryName != null)

    fun row(
        entry: ProposedEntry,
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
            amountText = typedAmounts[entry.id] ?: entry.amount?.let { Keypad.minorToPlain(it.minor) }.orEmpty(),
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
        )
    }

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
