package app.pennypulse.core.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtField
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.format.DateLabels
import java.time.LocalDate
import java.time.YearMonth

/**
 * The debt fields (P18), shared by the category form, the debt sheet and onboarding's mini-form, so they cannot drift. Only existing
 * pieces: [ChoiceChip], [DialogLabel], [DialogInput], [ErrorLine]. The fields follow the chosen type: an EMI needs an amount and EMIs
 * left, with "Last EMI: <month>" live under it; borrowed money an amount; any other debt an amount and a date. [problems] show per
 * field once the user has tried to save.
 */
@Composable
fun DebtFields(
    draft: DebtDraft,
    lastEmi: YearMonth?,
    problems: List<DebtProblem>,
    today: LocalDate,
    onChange: (DebtDraft) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        DialogLabel(stringResource(R.string.debt_type_label), Modifier.padding(top = PennyTheme.spacing.s14))
        Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
            ChoiceChip(stringResource(R.string.debt_type_emi), draft.type == DebtType.EMI, { onChange(draft.copy(type = DebtType.EMI)) })
            ChoiceChip(stringResource(R.string.debt_type_borrowed), draft.type == DebtType.BORROWED, { onChange(draft.copy(type = DebtType.BORROWED)) })
            ChoiceChip(stringResource(R.string.debt_type_other), draft.type == DebtType.ONE_TIME, { onChange(draft.copy(type = DebtType.ONE_TIME)) })
        }
        when (draft.type) {
            DebtType.EMI -> EmiFields(draft, lastEmi, problems, onChange)
            DebtType.BORROWED -> BorrowedFields(draft, problems, today, onChange)
            DebtType.ONE_TIME -> OtherFields(draft, problems, today, onChange)
        }
    }
}

@Composable
private fun EmiFields(
    draft: DebtDraft,
    lastEmi: YearMonth?,
    problems: List<DebtProblem>,
    onChange: (DebtDraft) -> Unit,
) {
    Field(R.string.debt_emi_label, draft.amount, { onChange(draft.copy(amount = it)) }, DebtField.EMI_AMOUNT, problems, KeyboardType.Decimal, "₹")
    Field(R.string.debt_emis_left_label, draft.emisLeft, {
        onChange(draft.copy(emisLeft = it.filter(Char::isDigit).take(MAX_DIGITS)))
    }, DebtField.EMIS_LEFT, problems, KeyboardType.Number)
    lastEmi?.let {
        BasicText(
            stringResource(R.string.debt_last_emi, DateLabels.monthYear(it)),
            style = PennyTheme.type.s11.colored(PennyTheme.colors.muted),
            modifier = Modifier.padding(top = PennyTheme.spacing.s7),
        )
    }
    Field(R.string.debt_day_label, draft.dueDay, {
        onChange(draft.copy(dueDay = it.filter(Char::isDigit).take(2)))
    }, DebtField.DUE_DAY, problems, KeyboardType.Number, hint = R.string.debt_day_hint)
}

@Composable
private fun BorrowedFields(
    draft: DebtDraft,
    problems: List<DebtProblem>,
    today: LocalDate,
    onChange: (DebtDraft) -> Unit,
) {
    Field(R.string.debt_owed_label, draft.amount, { onChange(draft.copy(amount = it)) }, DebtField.TOTAL_OWED, problems, KeyboardType.Decimal, "₹")
    DialogLabel(stringResource(R.string.debt_from_label), Modifier.padding(top = PennyTheme.spacing.s14))
    DialogInput(draft.counterparty, { onChange(draft.copy(counterparty = it)) }, stringResource(R.string.debt_from_label))
    DateField(R.string.debt_payback_label, draft.dueOn, null, problems, today, { onChange(draft.copy(dueOn = it)) })
}

@Composable
private fun OtherFields(
    draft: DebtDraft,
    problems: List<DebtProblem>,
    today: LocalDate,
    onChange: (DebtDraft) -> Unit,
) {
    Field(R.string.debt_amount_label, draft.amount, { onChange(draft.copy(amount = it)) }, DebtField.TOTAL_OWED, problems, KeyboardType.Decimal, "₹")
    DateField(R.string.debt_due_label, draft.dueOn, DebtField.DUE_ON, problems, today, { onChange(draft.copy(dueOn = it)) })
}

@Composable
private fun Field(
    label: Int,
    value: String,
    onValue: (String) -> Unit,
    field: DebtField,
    problems: List<DebtProblem>,
    keyboard: KeyboardType,
    prefix: String? = null,
    hint: Int? = null,
) {
    DialogLabel(stringResource(label), Modifier.padding(top = PennyTheme.spacing.s14))
    DialogInput(
        value,
        onValue,
        stringResource(label),
        placeholder = hint?.let { stringResource(it) }.orEmpty(),
        keyboardType = keyboard,
        prefix = prefix,
    )
    problems.firstOrNull { it.field == field }?.let { ErrorLine(problemText(it)) }
}

/** A date row styled like [DialogInput]; tapping opens the platform date picker. [field] is null when the date is optional. */
@Composable
private fun DateField(
    label: Int,
    value: LocalDate?,
    field: DebtField?,
    problems: List<DebtProblem>,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
) {
    val c = PennyTheme.colors
    val context = LocalContext.current
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    val text = value?.let { DateLabels.dayMonthYear(it) }
    DialogLabel(stringResource(label), Modifier.padding(top = PennyTheme.spacing.s14))
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.bg, shape).pennyBorder(c.hairline, shape)
            .clickable(role = Role.Button) {
                val d = value ?: today
                DatePickerDialog(context, { _, y, m, day -> onPick(LocalDate.of(y, m + 1, day)) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
            }
            .padding(horizontal = PennyTheme.spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text ?: stringResource(R.string.debt_pick_date), style = PennyTheme.type.s145.colored(if (text == null) c.mutedDim else c.ink))
    }
    field?.let { f -> problems.firstOrNull { it.field == f }?.let { ErrorLine(problemText(it)) } }
}

@Composable
internal fun problemText(problem: DebtProblem): String =
    stringResource(
        when (problem.field) {
            DebtField.EMI_AMOUNT -> R.string.debt_err_emi
            DebtField.EMIS_LEFT -> R.string.debt_err_emis_left
            DebtField.DUE_DAY -> R.string.debt_err_day
            DebtField.TOTAL_OWED -> R.string.debt_err_owed
            DebtField.DUE_ON -> R.string.debt_err_due
            DebtField.NAME -> R.string.debt_err_owed
        },
    )

private const val MAX_DIGITS = 3
