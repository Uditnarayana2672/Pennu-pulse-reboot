package app.pennypulse.feature.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.ChoiceChip
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.domain.affordability.AffordForm
import app.pennypulse.domain.affordability.InputKind
import app.pennypulse.domain.affordability.ManualAfford
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import java.time.LocalDate

/**
 * The "Can I afford?" sheet (LLD 24 AF17, sketch 5): amount, by when, and an EMI offer if there is one. It runs the same engine and
 * the same report as asking in words, on the phone, with no model, so it works offline and with the allowance used up. Check stays
 * off until the form makes a request; the date is typed (d-m-yyyy or yyyy-mm-dd), so nothing is added that the sketch does not show.
 */
@Composable
internal fun AffordSheetView(
    today: LocalDate,
    onCheck: (label: String, form: AffordForm) -> Unit,
    onCancel: () -> Unit,
) {
    var amount by remember { mutableStateOf("") }
    var by by remember { mutableStateOf("") }
    var offer by remember { mutableStateOf(false) }
    var months by remember { mutableStateOf("") }
    var monthly by remember { mutableStateOf("") }
    val minor = ManualAfford.amount(amount)
    val day = by.takeIf { it.isNotBlank() }?.let { ManualAfford.day(it, today) }
    val form = minor?.let {
        AffordForm(it, day, months.toIntOrNull().takeIf { offer }, ManualAfford.amount(monthly).takeIf { offer })
    }
    val valid = form != null && (by.isBlank() || day != null) && ManualAfford.case(form, today) != null
    val label = stringResource(R.string.chat_afford_user, MoneyFormatter.format(Money(minor ?: 0L)))
    Column(Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s8), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        BasicText(stringResource(R.string.chat_afford_title), style = PennyTheme.type.s14.medium())
        TextBox(amount, stringResource(R.string.chat_afford_amount), InputKind.AMOUNT, Modifier.fillMaxWidth()) { amount = it }
        TextBox(by, stringResource(R.string.chat_afford_by), InputKind.TEXT, Modifier.fillMaxWidth()) { by = it }
        ChoiceChip(stringResource(R.string.chat_afford_offer), offer, { offer = !offer })
        if (offer) {
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
                TextBox(months, stringResource(R.string.chat_afford_months), InputKind.NUMBER, Modifier.weight(1f)) { months = it }
                TextBox(monthly, stringResource(R.string.chat_afford_monthly), InputKind.AMOUNT, Modifier.weight(1f)) { monthly = it }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            PennyButton(stringResource(R.string.chat_afford_cancel), onCancel, Modifier.weight(1f), style = ButtonStyle.Secondary)
            PennyButton(stringResource(R.string.chat_afford_check), { form?.let { onCheck(label, it) } }, Modifier.weight(1f), enabled = valid)
        }
    }
}
