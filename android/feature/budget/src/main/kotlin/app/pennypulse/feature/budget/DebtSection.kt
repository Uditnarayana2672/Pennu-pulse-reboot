package app.pennypulse.feature.budget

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.DebtFields
import app.pennypulse.core.ui.components.DialogHeader
import app.pennypulse.core.ui.components.ErrorLine
import app.pennypulse.core.ui.components.IconTile
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennyCard
import app.pennypulse.core.ui.components.PennyDialog
import app.pennypulse.core.ui.components.PennyTag
import app.pennypulse.core.ui.components.SectionTitle
import app.pennypulse.core.ui.components.StatusPill
import app.pennypulse.core.ui.components.StatusTone
import app.pennypulse.core.ui.components.TokenIcon
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.domain.debt.DebtRow
import app.pennypulse.domain.debt.DebtTag
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.format.DateLabels
import app.pennypulse.domain.money.MoneyFormatter

/**
 * The Debt section (P18): a small heading and one row per Debt category. Row title is always the category name; the person, when there
 * is one, goes in the second line. No pace bar and no flexibility on a Debt row. The whole section is hidden when there is no Debt
 * category (the caller only shows it for a non-empty list).
 */
@Composable
internal fun DebtSection(
    rows: List<DebtRow>,
    closed: Boolean,
    actions: BudgetActions,
) {
    Column {
        SectionTitle(
            stringResource(R.string.debt_heading),
            Modifier.padding(start = PennyTheme.spacing.s3, end = PennyTheme.spacing.s3, top = PennyTheme.spacing.s18, bottom = PennyTheme.spacing.s9),
        )
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s21)) {
            rows.forEach { DebtRowCard(it, enabled = !closed, actions) }
        }
    }
}

@Composable
private fun DebtRowCard(
    row: DebtRow,
    enabled: Boolean,
    actions: BudgetActions,
) {
    val c = PennyTheme.colors
    PennyCard(Modifier.fillMaxWidth()) {
        Column(
            Modifier.clickable(enabled = enabled, role = Role.Button) { actions.onOpenDebt(row.categoryId) }
                .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s13),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
                IconTile(glyph = "", size = 28.dp, radius = PennyTheme.radii.r8, content = { TokenIcon(row.icon, size = 15.dp) })
                Column(Modifier.weight(1f)) {
                    BasicText(row.name, style = PennyTheme.type.s13.medium(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicText(
                        debtLine(row),
                        style = PennyTheme.type.s105.colored(c.muted),
                        modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                    )
                }
                DebtTagPill(row.tag)
            }
            if (row.tag == DebtTag.FINISHED) {
                BasicText(
                    stringResource(R.string.debt_archive),
                    style = PennyTheme.type.s115.medium().colored(c.accent),
                    modifier = Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { actions.onArchiveDebt(row.categoryId) }
                        .padding(top = PennyTheme.spacing.s7),
                )
            }
        }
    }
}

@Composable
private fun DebtTagPill(tag: DebtTag) {
    val label = when (tag) {
        DebtTag.ADD_DETAILS -> R.string.debt_tag_add_details
        DebtTag.PAID -> R.string.status_paid
        DebtTag.PART_PAID -> R.string.status_part_paid
        DebtTag.DUE -> R.string.status_due
        DebtTag.NOT_LOGGED -> R.string.debt_tag_not_logged
        DebtTag.OVERDUE -> R.string.debt_tag_overdue
        DebtTag.FINISHED -> R.string.debt_tag_finished
        DebtTag.NONE -> null
    }?.let { stringResource(it) } ?: return
    when (tag) {
        DebtTag.PAID, DebtTag.PART_PAID, DebtTag.DUE -> StatusPill(label, StatusTone.Ok)
        DebtTag.NOT_LOGGED -> StatusPill(label, StatusTone.Warn)
        DebtTag.OVERDUE -> StatusPill(label, StatusTone.Bad)
        else -> PennyTag(label)
    }
}

/** The second line, with as few words as the state allows (Udit, 2 Dec). Parts are joined with " · ". */
@Composable
private fun debtLine(row: DebtRow): String {
    val res = LocalContext.current.resources
    val ends = row.lastMonth?.let { res.getString(R.string.debt_ends, DateLabels.monthYear(it)) }
    val parts = when (row.tag) {
        DebtTag.ADD_DETAILS -> listOf(res.getString(R.string.debt_add_details_line))
        DebtTag.FINISHED -> listOf(
            if (row.type ==
                DebtType.EMI
            ) {
                res.getString(R.string.debt_line_last_emi, row.lastMonth?.let(DateLabels::monthYear).orEmpty())
            } else {
                res.getString(R.string.debt_line_all_paid)
            },
        )
        else -> when (row.type) {
            DebtType.EMI -> emiParts(row, res, ends)
            else -> owedParts(row, res)
        }
    }
    return parts.filterNotNull().joinToString(" · ")
}

private fun emiParts(
    row: DebtRow,
    res: android.content.res.Resources,
    ends: String?,
): List<String?> {
    val left = res.getQuantityString(R.plurals.debt_emis_left, row.emisLeft, row.emisLeft)
    val short = res.getString(R.string.debt_left_short, row.emisLeft)
    val day = row.nextDue?.let(DateLabels::dayMonth).orEmpty()
    return when (row.tag) {
        DebtTag.PAID -> listOf(res.getString(R.string.status_paid), left, ends)
        DebtTag.PART_PAID -> listOf(
            res.getString(R.string.debt_line_part_paid, MoneyFormatter.formatRounded(row.paid), MoneyFormatter.formatRounded(row.due)),
            short,
            ends,
        )
        DebtTag.DUE -> listOf(res.getString(R.string.debt_line_due, MoneyFormatter.formatRounded(row.due - row.paid), day), short, ends)
        DebtTag.NOT_LOGGED -> listOf(res.getString(R.string.debt_line_not_logged), res.getString(R.string.debt_line_was_due, day))
        else -> listOf(left, ends)
    }
}

private fun owedParts(
    row: DebtRow,
    res: android.content.res.Resources,
): List<String?> {
    val amount = MoneyFormatter.formatRounded(row.remaining)
    val person = row.counterparty
    val due = row.dueOn?.let { res.getString(R.string.debt_line_due_date, DateLabels.dayMonth(it)) }
    return when {
        row.tag == DebtTag.NONE ->
            listOf(if (person != null) res.getString(R.string.debt_line_owed_to, amount, person) else res.getString(R.string.debt_line_owed, amount))
        else -> listOf(res.getString(R.string.debt_line_left, amount), person?.let { res.getString(R.string.debt_line_to, it) }, due)
    }
}

/** The debt sheet: the same fields as the category form, plus Archive at any time (it covers a loan paid off early). */
@Composable
internal fun DebtDialog(
    form: DebtForm,
    actions: BudgetActions,
) {
    val c = PennyTheme.colors
    PennyDialog(form.name, actions.onCloseDebt) {
        DialogHeader(
            form.name,
            actions.onCloseDebt,
            leading = { IconTile(glyph = "", size = 34.dp, radius = PennyTheme.radii.r10, content = { TokenIcon(form.icon, size = 17.dp, tint = c.muted) }) },
        )
        DebtFields(form.draft, form.lastEmi, if (form.tried) form.problems else emptyList(), form.today, actions.onDebtChange)
        form.error?.let { ErrorLine(it) }
        Column(Modifier.padding(top = PennyTheme.spacing.s18), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
            PennyButton(
                stringResource(R.string.debt_save),
                actions.onSaveDebt,
                Modifier.fillMaxWidth(),
                size = ButtonSize.Compact,
                radius = PennyTheme.radii.r11,
            )
            PennyButton(
                stringResource(R.string.debt_archive),
                { actions.onArchiveDebt(form.categoryId) },
                Modifier.fillMaxWidth(),
                style = ButtonStyle.Outline,
                size = ButtonSize.Compact,
                radius = PennyTheme.radii.r11,
            )
        }
    }
}
