package app.pennypulse.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ai.afford.AskSheet
import app.pennypulse.core.ai.afford.SheetField
import app.pennypulse.core.ai.afford.SheetRow
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.ChoiceChip
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PickRow
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.affordability.InputKind

/**
 * The cards of an affordability ask (LLD 24 N13, N23, N25, N27): the facts check, the EMI offer form, a multi-select and the cut picker.
 * Built only from the app's own rows, chips, buttons and text boxes, in theme tokens; the words all arrive in [sheet], in the user's language.
 * One reply goes back as `(label, value)`; [AffordReplies] reads the value.
 */
@Composable
internal fun AskSheetView(
    ask: TurnAction.Ask,
    sheet: AskSheet,
    onReply: (label: String, value: String) -> Unit,
) {
    val c = PennyTheme.colors
    Column(Modifier.fillMaxWidth().padding(PennyTheme.spacing.s12), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        BasicText(ask.text, modifier = Modifier.fillMaxWidth(), style = PennyTheme.type.s14.medium())
        sheet.reason?.let { BasicText(it, modifier = Modifier.fillMaxWidth(), style = PennyTheme.type.s115.colored(c.mutedBright)) }
        when {
            sheet.cut != null -> CutBody(sheet, onReply)
            sheet.fields.isNotEmpty() -> FormBody(sheet, onReply)
            sheet.rows.isNotEmpty() -> FactsBody(sheet, onReply)
            else -> MultiBody(sheet, onReply)
        }
    }
}

@Composable
private fun FactsBody(
    sheet: AskSheet,
    onReply: (String, String) -> Unit,
) {
    val edits = remember(sheet) { mutableStateMapOf<String, String>() }
    sheet.rows.forEach { row -> FactRow(row, edits[row.key].orEmpty()) { edits[row.key] = it } }
    Buttons(sheet) { send ->
        val changed = edits.filterValues { it.isNotBlank() }
        if (!send) {
            onReply(sheet.skip.orEmpty(), "skip:")
        } else if (changed.isEmpty()) {
            onReply(sheet.confirm.orEmpty(), "facts:ok")
        } else {
            onReply(sheet.confirm.orEmpty(), "facts:" + changed.entries.joinToString(";") { "${it.key}=${it.value.trim()}" })
        }
    }
}

@Composable
private fun FactRow(
    row: SheetRow,
    value: String,
    onChange: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        BasicText(row.label, modifier = Modifier.weight(1f), style = PennyTheme.type.s13.colored(PennyTheme.colors.ink))
        TextBox(value, row.shown.orEmpty(), row.input, Modifier.weight(1f), onChange)
    }
}

@Composable
private fun FormBody(
    sheet: AskSheet,
    onReply: (String, String) -> Unit,
) {
    val typed = remember(sheet) { mutableStateMapOf<String, String>().apply { sheet.fields.forEach { f -> f.prefill?.let { put(f.key, it) } } } }
    val picked = remember(sheet) { mutableStateMapOf<String, String>() }
    sheet.fields.forEach { f ->
        FormField(f, typed[f.key].orEmpty(), picked[f.key], {
            typed[f.key] = it
            picked.remove(f.key)
        }, {
            picked[f.key] = it
            typed.remove(f.key)
        })
    }
    Buttons(sheet) { send ->
        if (!send) {
            onReply(sheet.skip.orEmpty(), "skip:")
        } else {
            val values = sheet.fields.mapNotNull { f -> (picked[f.key] ?: typed[f.key]?.trim())?.takeIf { it.isNotEmpty() }?.let { "${f.key}=$it" } }
            onReply(sheet.confirm.orEmpty(), "form:" + values.joinToString(";"))
        }
    }
}

@Composable
private fun FormField(
    field: SheetField,
    typed: String,
    picked: String?,
    onType: (String) -> Unit,
    onPick: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
        BasicText(field.label, style = PennyTheme.type.s115.colored(PennyTheme.colors.mutedBright))
        if (field.options.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                field.options.forEach { o -> ChoiceChip(o.label, picked == o.id, { onPick(o.id) }) }
            }
        }
        if (field.input != InputKind.TEXT) TextBox(typed, if (field.options.isEmpty()) field.label else "…", field.input, Modifier.fillMaxWidth(), onType)
    }
}

@Composable
private fun CutBody(
    sheet: AskSheet,
    onReply: (String, String) -> Unit,
) {
    val cut = checkNotNull(sheet.cut)
    val amounts = remember(sheet) { mutableStateMapOf<String, String>().apply { cut.rows.forEach { put(it.categoryId, it.amount) } } }
    cut.rows.forEach { row ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            BasicText(row.name, modifier = Modifier.weight(1f), style = PennyTheme.type.s13.colored(PennyTheme.colors.ink))
            TextBox(amounts[row.categoryId].orEmpty(), "0", InputKind.AMOUNT, Modifier.weight(1f)) { amounts[row.categoryId] = it }
        }
    }
    // The live line re-runs the engine on every edit (N27): "Still ₹2,300 short" becomes "✓ Safe by 12 Jan".
    BasicText(cut.preview(amounts.toMap()), modifier = Modifier.fillMaxWidth(), style = PennyTheme.type.s13.medium().colored(PennyTheme.colors.ink))
    Buttons(sheet) { send ->
        if (!send) {
            onReply(sheet.skip.orEmpty(), "skip:")
        } else {
            onReply(sheet.confirm.orEmpty(), "cuts:" + amounts.filterValues { it.isNotBlank() }.entries.joinToString(";") { "${it.key}=${it.value.trim()}" })
        }
    }
}

@Composable
private fun MultiBody(
    sheet: AskSheet,
    onReply: (String, String) -> Unit,
) {
    var chosen by remember(sheet) { mutableStateOf(emptyList<String>()) }
    sheet.options.forEach { o ->
        PickRow(o.label, o.id in chosen, { chosen = if (o.id in chosen) chosen - o.id else chosen + o.id }) {}
    }
    PennyButton(
        sheet.confirm.orEmpty(),
        { onReply(sheet.options.filter { it.id in chosen }.joinToString(", ") { it.label }, "choice:" + chosen.joinToString(",")) },
        Modifier.fillMaxWidth(),
        enabled = chosen.isNotEmpty(),
        size = ButtonSize.Regular,
    )
}

@Composable
private fun Buttons(
    sheet: AskSheet,
    onTap: (send: Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        sheet.skip?.let { PennyButton(it, { onTap(false) }, Modifier.weight(1f), style = ButtonStyle.Secondary) }
        PennyButton(sheet.confirm.orEmpty(), { onTap(true) }, Modifier.weight(1f))
    }
}

@Composable
internal fun TextBox(
    value: String,
    hint: String,
    input: InputKind,
    modifier: Modifier,
    onChange: (String) -> Unit,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    val keyboard = when (input) {
        InputKind.AMOUNT, InputKind.PERCENT -> KeyboardType.Decimal
        InputKind.NUMBER, InputKind.DAY -> KeyboardType.Number
        else -> KeyboardType.Text
    }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        textStyle = PennyTheme.type.s14.colored(c.ink),
        cursorBrush = SolidColor(c.ink),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = modifier,
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).background(c.surface, shape).pennyBorder(c.hairline, shape)
                    .padding(horizontal = PennyTheme.spacing.s12, vertical = PennyTheme.spacing.s11),
            ) {
                if (value.isEmpty()) BasicText(hint, style = PennyTheme.type.s14.colored(c.mutedDim), maxLines = 1)
                inner()
            }
        },
    )
}
