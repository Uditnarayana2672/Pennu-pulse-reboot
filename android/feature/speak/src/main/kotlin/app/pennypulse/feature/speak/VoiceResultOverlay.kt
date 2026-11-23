package app.pennypulse.feature.speak

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.ChoicePicker
import app.pennypulse.core.ui.components.ErrorLine
import app.pennypulse.core.ui.components.PickChoice
import app.pennypulse.core.ui.components.ReviewForm
import app.pennypulse.core.ui.components.ReviewFormActions
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.MoneyFormatter

data class ReviewActions(
    val form: ReviewFormActions = ReviewFormActions(),
    val onClose: () -> Unit = {},
    val onClosePicker: () -> Unit = {},
    val onPickCategory: (String) -> Unit = {},
    val onPickAccount: (String?) -> Unit = {},
)

/**
 * The voice result form over the last page (PP-D66, THEME.md §5): the theme's see-through `aiScrim` (the host blurs the page
 * underneath on Android 12+, FC-115), close at the top right, what was said as a bubble top right, then one card with every entry.
 * Back or close discards, like the comp; nothing is saved until Save.
 */
@Composable
fun VoiceResultOverlay(
    state: ReviewUiState,
    actions: ReviewActions,
) {
    if (!state.open) return
    val c = PennyTheme.colors
    val title = stringResource(R.string.review_pane)
    BackHandler(onBack = actions.onClose)
    Box(
        Modifier.fillMaxSize().background(c.aiScrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
            .semantics { paneTitle = title },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = PennyTheme.spacing.s16, end = PennyTheme.spacing.s12, top = PennyTheme.spacing.s14),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(stringResource(R.string.review_heading), style = PennyTheme.type.s115.colored(c.muted), modifier = Modifier.weight(1f))
                val close = stringResource(R.string.review_close)
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button, onClick = actions.onClose).semantics { contentDescription = close },
                    contentAlignment = Alignment.Center,
                ) { TablerIcon("x", size = 19.dp, tint = c.ink) }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = PennyTheme.spacing.s14, vertical = PennyTheme.spacing.s6),
                verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12),
            ) {
                state.transcript?.let { TranscriptBubble(it) }
                if (state.changed) ErrorLine(stringResource(R.string.review_changed))
                ReviewForm(
                    rows = state.rows,
                    totalText = MoneyFormatter.format(state.total),
                    saveCount = state.saveCount,
                    actions = actions.form,
                    busy = state.busy,
                )
            }
        }
        when (val p = state.picker) {
            is ReviewPicker.Category -> CategoryPicker(state, p, actions)
            is ReviewPicker.Account -> AccountPicker(state, p, actions)
            null -> Unit
        }
    }
}

/** What the user said: the `soft` bubble at the top right (comp `.ubub`). */
@Composable
internal fun TranscriptBubble(text: String) {
    val c = PennyTheme.colors
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier.widthIn(
                max = 300.dp,
            ).background(c.soft, RoundedCornerShape(PennyTheme.radii.r16, PennyTheme.radii.r16, PennyTheme.radii.r4, PennyTheme.radii.r16))
                .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s10),
        ) {
            BasicText(text, style = PennyTheme.type.s13.colored(c.onSoft))
            BasicText(
                stringResource(R.string.review_by_voice),
                style = PennyTheme.type.s95.colored(c.onSoft.copy(alpha = 0.6f)),
                modifier = Modifier.align(Alignment.End).padding(top = PennyTheme.spacing.s3),
            )
        }
    }
}

@Composable
private fun CategoryPicker(
    state: ReviewUiState,
    picker: ReviewPicker.Category,
    actions: ReviewActions,
) {
    val kind = if (picker.income) CategoryKind.INCOME else CategoryKind.EXPENSE
    ChoicePicker(
        title = stringResource(R.string.review_pick_category),
        choices = state.categories.filter { it.kind == kind }.map { PickChoice(it.id, it.name, it.icon) },
        selectedName = state.rows.firstOrNull { it.id == picker.rowId }?.categoryLabel,
        onPick = { id -> id?.let(actions.onPickCategory) },
        onDismiss = actions.onClosePicker,
    )
}

@Composable
private fun AccountPicker(
    state: ReviewUiState,
    picker: ReviewPicker.Account,
    actions: ReviewActions,
) {
    ChoicePicker(
        title = stringResource(if (picker.income) R.string.review_received_into else R.string.review_paid_from),
        choices = state.accounts.map { PickChoice(it.account.id, it.account.name, it.account.icon ?: "tabler:wallet") } +
            PickChoice(null, stringResource(R.string.review_no_account), null),
        selectedName = state.rows.firstOrNull { it.id == picker.rowId }?.accountLabel ?: stringResource(R.string.review_no_account),
        onPick = actions.onPickAccount,
        onDismiss = actions.onClosePicker,
    )
}
