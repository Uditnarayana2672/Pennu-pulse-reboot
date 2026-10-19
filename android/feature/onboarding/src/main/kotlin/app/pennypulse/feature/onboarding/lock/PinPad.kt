package app.pennypulse.feature.onboarding.lock

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
            Box(
                Modifier.size(
                    12.dp,
                ).background(
                    if (filled) c.ink else androidx.compose.ui.graphics.Color.Transparent,
                    RoundedCornerShape(PennyTheme.radii.pill),
                )
                    .pennyBorder(if (filled) c.ink else c.hairlineStrong, RoundedCornerShape(PennyTheme.radii.pill)),
            )
        }
    }
}

/** 3x4 keypad in the + page's visual language: hairline-separated cells, 19sp digits, 64dp rows (larger than 48dp targets). */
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
    Column(modifier.fillMaxWidth()) {
        listOf("123", "456", "789").forEach { row ->
            Row(Modifier.fillMaxWidth()) { row.forEach { d -> Key(Modifier.weight(1f), d.toString()) { onDigit(d) } } }
        }
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(1f).height(64.dp), contentAlignment = Alignment.Center) { leading?.invoke() }
            Key(Modifier.weight(1f), "0") { onDigit('0') }
            Box(
                Modifier.weight(1f).height(64.dp).clickable(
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
        Box(
            Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s12).height(52.dp)
                .background(if (submitEnabled) c.ink else c.fillSubtle, RoundedCornerShape(PennyTheme.radii.r10))
                .pennyBorder(if (submitEnabled) c.ink else c.hairline, RoundedCornerShape(PennyTheme.radii.r10))
                .clickable(enabled = submitEnabled, role = Role.Button, onClick = onSubmit),
            contentAlignment = Alignment.Center,
        ) {
            TablerIcon("check", size = 20.dp, tint = if (submitEnabled) c.inkOnFill else c.mutedDim, contentDescription = stringResource(R.string.pin_confirm))
        }
    }
}

@Composable
private fun Key(modifier: Modifier, digit: String, onClick: () -> Unit) {
    Box(
        modifier.height(64.dp).clickable(
            interactionSource = remember {
                MutableInteractionSource()
            },
            indication = null,
            role = Role.Button,
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) { BasicText(digit, style = PennyTheme.type.s24.colored(PennyTheme.colors.ink)) }
}
