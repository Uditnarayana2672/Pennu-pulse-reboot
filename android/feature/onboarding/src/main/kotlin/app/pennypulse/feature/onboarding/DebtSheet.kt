package app.pennypulse.feature.onboarding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.DebtFields
import app.pennypulse.core.ui.components.DialogInput
import app.pennypulse.core.ui.components.DialogLabel
import app.pennypulse.core.ui.components.ErrorLine
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.SheetHeader
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.onboarding.CustomNameError

/**
 * "Any EMIs or loans?" (P18, Udit's answer to Q3): the mini-form behind the "EMI & Loans" tile. It adds Debt categories one at a time,
 * with "Add another", so people with no loans never see it and the step count does not change. The fields follow the chosen debt type.
 */
@Composable
internal fun DebtSheet(
    state: OnboardingUiState,
    form: DebtMiniForm,
    actions: OnboardingActions,
) {
    val c = PennyTheme.colors
    PennySheet(onDismiss = actions.onCloseDebt) {
        SheetHeader("receipt", stringResource(R.string.onboarding_debt_title), stringResource(R.string.onboarding_debt_sub))
        Column(
            Modifier.padding(horizontal = PennyTheme.spacing.s20, vertical = PennyTheme.spacing.s14),
            verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4),
        ) {
            state.custom.filter { it.key in state.debts }.forEach { t -> AddedDebt(t, state.debts.getValue(t.key), actions.onRemoveDebt) }
            DialogLabel(stringResource(R.string.onboarding_debt_name), Modifier.padding(top = PennyTheme.spacing.s8))
            DialogInput(
                form.name,
                actions.onDebtName,
                stringResource(R.string.onboarding_debt_name),
                placeholder = stringResource(R.string.onboarding_debt_name_hint),
            )
            form.nameError?.let {
                ErrorLine(stringResource(if (it == CustomNameError.BLANK) R.string.onboarding_new_blank else R.string.onboarding_new_duplicate))
            }
            DebtFields(form.draft, form.lastEmi, if (form.tried) form.problems else emptyList(), state.today, actions.onDebtChange)
            PennyButton(
                stringResource(R.string.onboarding_debt_add),
                { actions.onAddDebt(false) },
                Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s14),
                size = ButtonSize.Compact,
            )
            PennyButton(
                stringResource(R.string.onboarding_debt_another),
                { actions.onAddDebt(true) },
                Modifier.fillMaxWidth(),
                style = ButtonStyle.Secondary,
                size = ButtonSize.Compact,
            )
            BasicText(
                stringResource(R.string.onboarding_debt_skip),
                style = PennyTheme.type.s115.colored(c.muted),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = actions.onCloseDebt)
                    .padding(top = PennyTheme.spacing.s12),
            )
        }
    }
}

@Composable
private fun AddedDebt(
    template: CategoryTemplate,
    input: DebtInput,
    onRemove: (String) -> Unit,
) {
    val c = PennyTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
    ) {
        BasicText(template.name, style = PennyTheme.type.s13, modifier = Modifier.weight(1f))
        (input.emiAmount ?: input.totalOwed)?.let { BasicText(MoneyFormatter.formatRounded(it), style = PennyTheme.type.s12.colored(c.muted)) }
        Row(
            Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onRemove(template.key) }.padding(horizontal = PennyTheme.spacing.s8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TablerIcon("x", size = 15.dp, tint = c.muted, contentDescription = stringResource(R.string.onboarding_debt_remove))
        }
    }
}
