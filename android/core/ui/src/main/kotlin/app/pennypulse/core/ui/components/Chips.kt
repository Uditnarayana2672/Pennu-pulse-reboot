package app.pennypulse.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.pennyBorder
import java.util.Locale

/**
 * The pill chip of the comp's `chip(on)`: 10.5px uppercase, 5px 8px padding, radius 8, 0.5px border; selected = ink fill.
 * Used for rollover, bucket, "why" and pin toggles. Sized exactly as the comp draws it; the 48dp touch-target question (S-NF-3)
 * is an open decision recorded in docs/progress.md section 6.
 */
@Composable
fun PennyChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r8)
    Box(
        modifier
            .background(if (selected) c.ink else Color.Transparent, shape)
            .pennyBorder(if (selected) c.ink else c.hairlineMedium, shape)
            .clickable(
                interactionSource = remember {
                    MutableInteractionSource()
                },
                indication = null,
                role = Role.Switch,
                onClick = onClick,
            )
            .semantics { this.selected = selected }
            .padding(horizontal = PennyTheme.spacing.s8, vertical = PennyTheme.spacing.s5),
    ) {
        BasicText(
            text.uppercase(Locale.ROOT),
            style = PennyTheme.type.chip.colored(if (selected) c.inkOnFill else c.muted),
            softWrap = false,
        )
    }
}

/** The status tag of the comp's `tag(on)` and the budget status chip: 10.5px uppercase, 4px 8px, radius 7. */
@Composable
fun PennyTag(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    background: Color? = null,
    contentColor: Color? = null,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r7)
    val bg = background ?: if (selected) c.ink else c.fillSubtle
    val fg = contentColor ?: if (selected) c.inkOnFill else c.muted
    val border = background ?: if (selected) c.ink else c.hairline
    Box(
        modifier
            .background(bg, shape)
            .pennyBorder(border, shape)
            .padding(horizontal = PennyTheme.spacing.s8, vertical = PennyTheme.spacing.s4),
    ) {
        BasicText(text.uppercase(Locale.ROOT), style = PennyTheme.type.tag.colored(fg), softWrap = false)
    }
}

/** Which status colour a pill takes: `ok`, `warn` or `bad` from the theme. */
enum class StatusTone { Ok, Warn, Bad }

/**
 * The comp's status tag: the tone colour at 17% as the fill, the solid tone colour as the text, 9.5px uppercase, radius 6.
 * The word is always shown, so the status never rests on colour alone.
 */
@Composable
fun StatusPill(
    text: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
) {
    val c = PennyTheme.colors
    val color = when (tone) {
        StatusTone.Ok -> c.ok
        StatusTone.Warn -> c.warn
        StatusTone.Bad -> c.bad
    }
    val shape = RoundedCornerShape(PennyTheme.radii.r6)
    Box(modifier.background(color.copy(alpha = PILL_ALPHA), shape).padding(horizontal = PILL_H, vertical = PILL_V)) {
        BasicText(text.uppercase(Locale.ROOT), style = PennyTheme.type.pill.colored(color), softWrap = false)
    }
}

private const val PILL_ALPHA = 0.17f
private val PILL_H = 7.dp
private val PILL_V = 3.5.dp

/** A budget status tag whose fill is the ramp colour at [spentTenths] and whose ink is chosen for contrast (S-BU-7). */
@Composable
fun RampStatusTag(
    text: String,
    spentTenths: Int,
    modifier: Modifier = Modifier,
) {
    val bg = RampColors.at(spentTenths)
    PennyTag(text, modifier, background = bg, contentColor = RampColors.inkOn(bg, PennyTheme.colors))
}
