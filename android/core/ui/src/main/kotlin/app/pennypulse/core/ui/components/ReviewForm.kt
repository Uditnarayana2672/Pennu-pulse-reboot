package app.pennypulse.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.debt.DebtProblem
import app.pennypulse.domain.debt.DebtType
import java.time.LocalTime

/** Why a row's amount needs a look: not said (never guessed), or the mistake check thinks it is wrong. */
enum class AmountAttention { NONE, EMPTY, SUSPICIOUS }

/** Which [app.pennypulse.domain.review.Proposal] kind a row shows. Only [LOG] rows exist before writes by chat (P13 part G). */
enum class ReviewRowKind(val hasAmount: Boolean) {
    LOG(true),
    NEW_CATEGORY(false),
    LIMIT(true),
    COPY_BUDGETS(false),
    NEW_ACCOUNT(true),
    EDIT(true),
    SETTING(false),

    /** A choice about spending; [ReviewRowUi.title] is its whole sentence. */
    CHOICE(false),
}

/**
 * One row of the review form (THEME.md §5 "Voice result form", LLD 07 §2), already resolved for display. [categoryLabel] null means
 * no category yet; [newCategory] marks "New category: Pet care?" (created only on Save). [accountLabel] null means no account.
 * [preview] is "Food will be 82% used after this" as (category name, percent).
 */
data class ReviewRowUi(
    val id: String,
    val amountText: String,
    val amountAttention: AmountAttention = AmountAttention.NONE,
    val categoryLabel: String? = null,
    val categoryIcon: String? = null,
    val newCategory: Boolean = false,
    val income: Boolean = false,
    val accountLabel: String? = null,
    val accountGuessed: Boolean = false,
    val note: String = "",
    val preview: Pair<String, Int>? = null,
    val possibleDuplicate: Boolean = false,
    val kind: ReviewRowKind = ReviewRowKind.LOG,
    /** The account's name ([ReviewRowKind.NEW_ACCOUNT]) or the setting's key ([ReviewRowKind.SETTING]). */
    val title: String? = null,
    /** The old amount of an edit ([ReviewRowKind.EDIT]) or the setting's new value ([ReviewRowKind.SETTING]). */
    val detail: String? = null,
    /** Time words from this row's own words (LLD 23 §4.1); the line shows only when there are some. */
    val time: StatedTime? = null,
    val daypart: Daypart? = null,
    /** What a new category will be as a debt (P18), shown instead of "New category, made on Save". */
    val debt: DebtSummary? = null,
)

/**
 * A debt said in chat or by voice, ready to read (P18): the type, the amount (the monthly EMI for an EMI, the amount owed otherwise),
 * the EMIs left, the due date and who is owed, each null when not said. [problems] are what the one debt validator found wrong.
 */
data class DebtSummary(
    val type: DebtType,
    val amount: String?,
    val emisLeft: String?,
    val dueOn: String?,
    val counterparty: String?,
    val problems: List<DebtProblem>,
)

data class ReviewFormActions(
    val onAmount: (String, String) -> Unit = { _, _ -> },
    val onCategory: (String) -> Unit = {},
    val onAccount: (String) -> Unit = {},
    val onNote: (String, String) -> Unit = { _, _ -> },
    /** A time picked on a row's time line, or null for "Time unknown". */
    val onTime: (String, LocalTime?) -> Unit = { _, _ -> },
    val onRemove: (String) -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onSave: () -> Unit = {},
)

/**
 * The review list as one card (THEME.md §5, comp `renderForm`): a heading with the total, one row per entry (category tile, a large
 * amount field, "Paid from · account", the note, remove), inline budget warnings, then Discard and Save N. Amounts are large because
 * they are the only safeguard against a misheard number (PP-D50). [saveCount] counts the rows that can be saved now.
 */
@Composable
fun ReviewForm(
    rows: List<ReviewRowUi>,
    totalText: String,
    saveCount: Int,
    actions: ReviewFormActions,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r14)
    Column(modifier.fillMaxWidth().background(c.surface, shape).pennyBorder(c.hairline, shape).padding(PennyTheme.spacing.s12)) {
        // A form of choices or setup rows alone holds no entry and no money to add up.
        val entries = rows.any { it.kind == ReviewRowKind.LOG }
        Row(Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s2), verticalAlignment = Alignment.Bottom) {
            BasicText(
                pluralStringResource(if (entries) R.plurals.ui_review_title else R.plurals.ui_review_changes_title, rows.size, rows.size),
                style = PennyTheme.type.s135.medium().heading(PennyTheme.type.headingFamily),
                modifier = Modifier.weight(1f),
            )
            if (entries) BasicText(stringResource(R.string.ui_review_total, totalText), style = PennyTheme.type.s11.colored(c.muted))
        }
        rows.forEachIndexed { i, row ->
            if (i > 0) RowDivider()
            ReviewRow(row, actions)
        }
        Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s12), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
            PennyButton(
                stringResource(R.string.ui_review_discard),
                actions.onDiscard,
                Modifier.weight(1f),
                style = ButtonStyle.Quiet,
                size = ButtonSize.Compact,
                radius = PennyTheme.radii.r11,
            )
            PennyButton(
                stringResource(R.string.ui_review_save, saveCount),
                actions.onSave,
                Modifier.weight(2f),
                enabled = saveCount > 0 && !busy,
                size = ButtonSize.Compact,
                radius = PennyTheme.radii.r11,
            )
        }
    }
}

@Composable
private fun ReviewRow(
    row: ReviewRowUi,
    actions: ReviewFormActions,
) {
    if (row.kind != ReviewRowKind.LOG) {
        ProposalRow(row, actions)
        return
    }
    val c = PennyTheme.colors
    Column(Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s10)) {
        Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
            CategoryTile(row) { actions.onCategory(row.id) }
            Column(Modifier.weight(1f)) {
                AmountField(row) { actions.onAmount(row.id, it) }
                AccountButton(row) { actions.onAccount(row.id) }
                NoteField(row.note) { actions.onNote(row.id, it) }
                RowTimeLine(row, actions)
            }
            val remove = stringResource(R.string.ui_review_remove)
            Box(
                Modifier.size(30.dp).clickable(role = Role.Button) { actions.onRemove(row.id) }.semantics { contentDescription = remove },
                contentAlignment = Alignment.Center,
            ) { TablerIcon("x", size = 15.dp, tint = c.muted) }
        }
        val warning = when {
            row.amountAttention == AmountAttention.SUSPICIOUS -> stringResource(R.string.ui_review_suspicious)
            row.possibleDuplicate -> stringResource(R.string.ui_review_duplicate)
            row.preview != null -> stringResource(R.string.ui_review_preview, row.preview.first, row.preview.second)
            else -> null
        }
        if (warning != null) {
            Row(Modifier.padding(top = PennyTheme.spacing.s7), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                TablerIcon("bolt", size = 13.dp, tint = c.warn)
                BasicText(warning, style = PennyTheme.type.s11.colored(c.warn))
            }
        }
    }
}

/**
 * A row that is not a log entry (setup, edit or a setting by chat): the same tile, a one-line summary, and the amount field when the
 * kind has an amount. Provisional look until the chat's inline form for writes is reviewed (P13 parts G and H).
 */
@Composable
private fun ProposalRow(
    row: ReviewRowUi,
    actions: ReviewFormActions,
) {
    val c = PennyTheme.colors
    val summary = when (row.kind) {
        ReviewRowKind.NEW_CATEGORY -> row.debt?.let { debtSummary(row.categoryLabel, it) } ?: stringResource(R.string.ui_review_kind_new_category)
        ReviewRowKind.LIMIT -> stringResource(R.string.ui_review_kind_limit)
        ReviewRowKind.COPY_BUDGETS -> stringResource(R.string.ui_review_kind_copy_budgets)
        ReviewRowKind.NEW_ACCOUNT -> stringResource(R.string.ui_review_kind_new_account, row.title.orEmpty())
        ReviewRowKind.EDIT -> stringResource(R.string.ui_review_kind_edit, row.detail.orEmpty())
        ReviewRowKind.SETTING -> stringResource(R.string.ui_review_kind_setting, row.title.orEmpty(), row.detail.orEmpty())
        ReviewRowKind.CHOICE -> row.title.orEmpty()
        ReviewRowKind.LOG -> ""
    }
    Row(Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s10), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
        if (row.categoryLabel != null) CategoryTile(row) { actions.onCategory(row.id) }
        Column(Modifier.weight(1f)) {
            BasicText(summary, style = PennyTheme.type.s115.colored(c.muted), modifier = Modifier.padding(bottom = PennyTheme.spacing.s6))
            // The fields the debt validator found wrong are said in red, in the words the category form uses.
            row.debt?.problems?.forEach { BasicText(problemText(it), style = PennyTheme.type.s115.colored(c.bad)) }
            if (row.kind.hasAmount) AmountField(row) { actions.onAmount(row.id, it) }
        }
        // A row that logs no entry is a change, and TalkBack says so.
        val remove = stringResource(R.string.ui_review_remove_change)
        Box(
            Modifier.size(30.dp).clickable(role = Role.Button) { actions.onRemove(row.id) }.semantics { contentDescription = remove },
            contentAlignment = Alignment.Center,
        ) { TablerIcon("x", size = 15.dp, tint = c.muted) }
    }
}

/** "Bike loan · Debt · ₹4,200/month · 14 left": what the new category will be, parts left out when not said. */
@Composable
private fun debtSummary(
    name: String?,
    debt: DebtSummary,
): String {
    val monthly = debt.amount?.takeIf { debt.type == DebtType.EMI }?.let { stringResource(R.string.ui_review_debt_per_month, it) }
    val parts = listOfNotNull(
        name,
        stringResource(R.string.ui_review_debt),
        monthly ?: debt.amount,
        debt.emisLeft?.let { stringResource(R.string.ui_review_debt_left, it) },
        debt.dueOn?.let { stringResource(R.string.ui_review_debt_due, it) },
        debt.counterparty?.let { stringResource(R.string.ui_review_debt_owed_to, it) },
    )
    return parts.joinToString(" · ")
}

/** The 62dp tile: the category's icon and short name, or "Pick" when there is none yet; "New" for a category made on Save. */
@Composable
private fun CategoryTile(
    row: ReviewRowUi,
    onClick: () -> Unit,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    val missing = row.categoryLabel == null
    val label = row.categoryLabel ?: stringResource(R.string.ui_review_pick_category)
    val description = stringResource(R.string.ui_review_category, label)
    Column(
        Modifier.size(62.dp).background(c.surfaceRaised, shape).pennyBorder(if (missing) c.bad else c.hairline, shape)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = description }
            .padding(PennyTheme.spacing.s4),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (missing) TablerIcon("plus", size = 18.dp, tint = c.bad) else TokenIcon(row.categoryIcon ?: "tabler:dots", size = 18.dp)
        BasicText(
            if (row.newCategory) stringResource(R.string.ui_review_new, label) else label,
            style = PennyTheme.type.s95.colored(if (missing) c.bad else c.ink).copy(textAlign = TextAlign.Center),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = PennyTheme.spacing.s3),
        )
    }
}

@Composable
private fun AmountField(
    row: ReviewRowUi,
    onChange: (String) -> Unit,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val border = when {
        focused -> c.accent
        row.amountAttention == AmountAttention.EMPTY -> c.bad
        row.amountAttention == AmountAttention.SUSPICIOUS -> c.warn
        else -> c.hairline
    }
    val label = stringResource(R.string.ui_review_amount)
    BasicTextField(
        value = row.amountText,
        onValueChange = onChange,
        singleLine = true,
        textStyle = PennyTheme.type.s20.medium(),
        cursorBrush = SolidColor(c.ink),
        interactionSource = interaction,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.bg, shape).pennyBorder(border, shape).padding(horizontal = PennyTheme.spacing.s10),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4),
            ) {
                BasicText(if (row.income) "+₹" else "₹", style = PennyTheme.type.s17.colored(c.muted))
                Box(Modifier.weight(1f)) {
                    if (row.amountText.isEmpty()) BasicText(stringResource(R.string.ui_review_amount_missing), style = PennyTheme.type.s15.colored(c.bad))
                    inner()
                }
            }
        },
    )
}

@Composable
private fun AccountButton(
    row: ReviewRowUi,
    onClick: () -> Unit,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r9)
    val prefix = stringResource(if (row.income) R.string.ui_review_received_into else R.string.ui_review_paid_from)
    val name = row.accountLabel ?: stringResource(R.string.ui_review_no_account)
    val guessed = if (row.accountGuessed) " " + stringResource(R.string.ui_review_last_used) else ""
    BasicText(
        text = androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(PennyTheme.type.s115.colored(c.muted).toSpanStyle())
            append("$prefix · ")
            pop()
            append(name)
            pushStyle(PennyTheme.type.s115.colored(c.muted).toSpanStyle())
            append(guessed)
            pop()
        },
        style = PennyTheme.type.s115,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = PennyTheme.spacing.s6).fillMaxWidth().heightIn(min = 32.dp).background(c.bg, shape)
            .pennyBorder(c.hairline, shape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s9, vertical = PennyTheme.spacing.s7),
    )
}

/** The row's time line, only when its words gave one ("Around 1 pm · from your words"); tapping it opens the shared time sheet. */
@Composable
private fun RowTimeLine(row: ReviewRowUi, actions: ReviewFormActions) {
    val text = timeLineText(row.time, row.daypart) ?: return
    var picking by rememberSaveable(row.id) { mutableStateOf(false) }
    EntryTimeLine(text, onClick = { picking = true }, modifier = Modifier.padding(top = PennyTheme.spacing.s4))
    if (picking) {
        EntryTimeSheet(
            initial = (row.time as? StatedTime.Exact)?.time ?: (row.time as? StatedTime.Approx)?.time,
            onSave = {
                actions.onTime(row.id, it)
                picking = false
            },
            onUnknown = {
                actions.onTime(row.id, null)
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun NoteField(
    note: String,
    onChange: (String) -> Unit,
) {
    val c = PennyTheme.colors
    val label = stringResource(R.string.ui_review_note)
    BasicTextField(
        value = note,
        onValueChange = onChange,
        singleLine = true,
        textStyle = PennyTheme.type.s115.colored(c.muted),
        cursorBrush = SolidColor(c.ink),
        modifier = Modifier.padding(top = PennyTheme.spacing.s6).fillMaxWidth().heightIn(min = 32.dp).semantics { contentDescription = label },
        decorationBox = { inner ->
            Column {
                Box(Modifier.padding(vertical = PennyTheme.spacing.s3)) {
                    if (note.isEmpty()) BasicText(label, style = PennyTheme.type.s115.colored(c.mutedDim))
                    inner()
                }
                RowDivider(color = c.hairline)
            }
        },
    )
}
