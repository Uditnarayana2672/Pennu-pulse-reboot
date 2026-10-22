package app.pennypulse.feature.onboarding.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.SelectedBorderWidth
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.lock.PinHasher
import app.pennypulse.feature.onboarding.R

/** Filled dots for typed digits, hollow for the remaining minimum length. No digit is ever shown. */
@Composable
fun PinDots(length: Int, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shown = maxOf(PinHasher.MIN_LENGTH, length)
    Row(
        modifier.semantics { contentDescription = "$length digits entered" },
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14),
    ) {
        repeat(shown) { i ->
            val filled = i < length
            val shape = RoundedCornerShape(PennyTheme.radii.pill)
            // The comp's dot: 13dp, a 1.5dp `muted` ring, filled with `accent` once entered.
            Box(
                Modifier.size(13.dp).background(if (filled) c.accent else androidx.compose.ui.graphics.Color.Transparent, shape)
                    .border(SelectedBorderWidth, if (filled) c.accent else c.muted, shape),
            )
        }
    }
}

/** 3x4 keypad of the comp: 62dp boxed keys (`surface`, 0.5px line, radius 16, 24sp) with 11dp gaps; the corner slots are bare. */
@Composable
fun PinPad(
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onSubmit: () -> Unit,
    submitEnabled: Boolean,
    deleteLabel: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = PennyTheme.colors
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11)) {
        listOf("123", "456", "789").forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11)) {
                row.forEach { d -> Key(Modifier.weight(1f), d.toString()) { onDigit(d) } }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11)) {
            Box(Modifier.weight(1f).height(KEY_HEIGHT), contentAlignment = Alignment.Center) { leading?.invoke() }
            Key(Modifier.weight(1f), "0") { onDigit('0') }
            Box(
                Modifier.weight(1f).height(KEY_HEIGHT).clickable(
                    interactionSource = remember {
                        MutableInteractionSource()
                    },
                    indication = null,
                    role = Role.Button,
                ) { onDelete() }
                    .semantics { contentDescription = deleteLabel },
                contentAlignment = Alignment.Center,
            ) { TablerIcon("backspace", size = 20.dp, tint = c.muted) }
        }
        val shape = RoundedCornerShape(PennyTheme.radii.r11)
        Box(
            Modifier.fillMaxWidth().height(52.dp)
                .background(if (submitEnabled) c.accent else c.fillSubtle, shape)
                .pennyBorder(if (submitEnabled) c.accent else c.hairline, shape)
                .clickable(enabled = submitEnabled, role = Role.Button, onClick = onSubmit),
            contentAlignment = Alignment.Center,
        ) {
            TablerIcon("check", size = 20.dp, tint = if (submitEnabled) c.onAccent else c.mutedDim, contentDescription = stringResource(R.string.pin_confirm))
        }
    }
}

private val KEY_HEIGHT = 62.dp

@Composable
private fun Key(modifier: Modifier, digit: String, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r16)
    Box(
        modifier.height(KEY_HEIGHT).background(c.surface, shape).pennyBorder(c.hairline, shape).clickable(
            interactionSource = remember {
                MutableInteractionSource()
            },
            indication = null,
            role = Role.Button,
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) { BasicText(digit, style = PennyTheme.type.s24.colored(c.ink)) }
}
