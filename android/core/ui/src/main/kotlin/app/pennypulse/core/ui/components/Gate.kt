package app.pennypulse.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium

/**
 * The small lock at the natural entry point of a locked feature (GateDecision.Locked, LLD 05 §7). One lock where the person would
 * start the feature, never a screen of locks. [contentDescription] says what it is, for example "Included in Pro".
 */
@Composable
fun LockBadge(contentDescription: String, modifier: Modifier = Modifier) {
    TablerIcon("lock", modifier = modifier, size = 14.dp, tint = PennyTheme.colors.mutedDim, contentDescription = contentDescription)
}

/**
 * "Used 10 of 10 this month · resets 1 Dec" (GateDecision.LimitReached) or "7 questions left this month", as a quiet line, with an
 * optional "See plans" link. The touch target of the link is at least 48dp tall.
 */
@Composable
fun AllowanceLine(
    text: String,
    modifier: Modifier = Modifier,
    plansLabel: String? = null,
    onSeePlans: (() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8), verticalAlignment = Alignment.CenterVertically) {
        BasicText(text, style = PennyTheme.type.s115.colored(PennyTheme.colors.muted), modifier = Modifier.weight(1f))
        if (plansLabel != null && onSeePlans != null) {
            Box(
                Modifier.heightIn(min = 48.dp).defaultMinSize(minWidth = 48.dp).clickable(role = Role.Button, onClick = onSeePlans),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    plansLabel,
                    style = PennyTheme.type.s115.medium().colored(PennyTheme.colors.accent),
                    modifier = Modifier.padding(horizontal = PennyTheme.spacing.s4),
                )
            }
        }
    }
}
