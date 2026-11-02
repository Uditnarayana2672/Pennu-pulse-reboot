package app.pennypulse.core.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.leading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder

private const val BADGE_TINT = 0.15f

/**
 * The comp's `.dlgov` + `.dlg` (P7): the `.55` scrim with 14dp of margin, and a `surface` card with a 0.5px line, radius 18 and 16dp
 * of padding. [centered] is the delete confirmation; the editors are anchored near the top. A tap on the scrim or back closes it;
 * TalkBack announces [title] as the pane.
 */
@Composable
fun PennyDialog(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    TourBlocker()
    BackHandler(onBack = onDismiss)
    val c = PennyTheme.colors
    val dismissLabel = stringResource(R.string.ui_dismiss)
    val shape = RoundedCornerShape(PennyTheme.radii.r18)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().background(c.scrim).clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ).semantics { contentDescription = dismissLabel },
        )
        Column(
            modifier
                .align(if (centered) Alignment.Center else Alignment.TopCenter)
                .padding(PennyTheme.spacing.s14)
                .fillMaxWidth()
                .semantics { paneTitle = title }
                .shadow(PennyTheme.spacing.s9, shape, ambientColor = c.shadow, spotColor = c.shadow)
                .background(c.surface, shape)
                .pennyBorder(c.hairline, shape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .padding(PennyTheme.spacing.s16),
            content = content,
        )
    }
}

/**
 * A yes/no question in a [PennyDialog]: a tinted badge, the question, one line naming what it acts on, then a quiet [no] and a
 * filled [yes]. [danger] paints the badge and "yes" in `bad` (the delete confirmation).
 */
@Composable
fun PennyConfirmDialog(
    glyph: String,
    title: String,
    summary: String,
    no: String,
    yes: String,
    onNo: () -> Unit,
    onYes: () -> Unit,
    danger: Boolean = true,
) {
    val c = PennyTheme.colors
    val tone = if (danger) c.bad else c.accent
    PennyDialog(title, onNo, centered = true) {
        Column(
            Modifier.fillMaxWidth().padding(
                start = PennyTheme.spacing.s4,
                end = PennyTheme.spacing.s4,
                top = PennyTheme.spacing.s6,
                bottom = PennyTheme.spacing.s2,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).background(tone.copy(alpha = BADGE_TINT), CircleShape), contentAlignment = Alignment.Center) {
                TablerIcon(glyph, size = 21.dp, tint = tone)
            }
            BasicText(
                title,
                style = PennyTheme.type.s16.medium().heading(PennyTheme.type.headingFamily).copy(textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = PennyTheme.spacing.s12),
            )
            BasicText(
                summary,
                style = PennyTheme.type.s11.colored(c.muted).leading(1.45f).copy(textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = PennyTheme.spacing.s7),
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s18), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
            PennyButton(no, onNo, Modifier.weight(1f), style = ButtonStyle.Quiet, size = ButtonSize.Compact, radius = PennyTheme.radii.r11)
            PennyButton(
                yes,
                onYes,
                Modifier.weight(1f),
                style = if (danger) ButtonStyle.Danger else ButtonStyle.Primary,
                size = ButtonSize.Compact,
                radius = PennyTheme.radii.r11,
            )
        }
    }
}
