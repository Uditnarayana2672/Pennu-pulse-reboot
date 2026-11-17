package app.pennypulse.core.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyPalettes
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.SelectedBorderWidth
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.theme.ThemeId

private data class ThemeCopy(@StringRes val name: Int, @StringRes val description: Int)

private fun ThemeId.copy() =
    when (this) {
        ThemeId.MIDNIGHT -> ThemeCopy(R.string.theme_midnight, R.string.theme_midnight_desc)
        ThemeId.DAYLIGHT -> ThemeCopy(R.string.theme_daylight, R.string.theme_daylight_desc)
        ThemeId.PARCHMENT -> ThemeCopy(R.string.theme_parchment, R.string.theme_parchment_desc)
        ThemeId.ROYAL -> ThemeCopy(R.string.theme_royal, R.string.theme_royal_desc)
        ThemeId.LILAC -> ThemeCopy(R.string.theme_lilac, R.string.theme_lilac_desc)
    }

/**
 * The Appearance picker of the comp: a two-column grid of cards (the fifth sits alone in the left column, as CSS grid places it),
 * each previewing its own palette; the selected one is outlined and ticked.
 */
@Composable
fun ThemePicker(
    selected: ThemeId,
    onSelect: (ThemeId) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
        ThemeId.entries.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s9)) {
                pair.forEach { id -> ThemeCard(id, id == selected, { onSelect(id) }, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ThemeCard(
    id: ThemeId,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = PennyTheme.colors
    val target = PennyPalettes.of(id)
    val copy = id.copy()
    val name = stringResource(copy.name)
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    val description = if (on) stringResource(R.string.theme_selected, name) else name
    Column(
        modifier
            .clip(shape)
            .background(current.bg, shape)
            .border(SelectedBorderWidth, if (on) current.accent else current.hairline, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Box(
            Modifier.fillMaxWidth().background(target.bg)
                .padding(start = PennyTheme.spacing.s11, top = PennyTheme.spacing.s11, end = PennyTheme.spacing.s11, bottom = PennyTheme.spacing.s9),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
                val chip = RoundedCornerShape(PennyTheme.radii.r4)
                Box(Modifier.size(PennyTheme.spacing.s15).background(target.accent, chip))
                Box(
                    Modifier.size(PennyTheme.spacing.s15).background(target.swatch, chip)
                        .pennyBorder(Color.Gray.copy(alpha = 0.35f), chip),
                )
            }
        }
        Column(
            Modifier.padding(start = PennyTheme.spacing.s10, top = PennyTheme.spacing.s8, end = PennyTheme.spacing.s10, bottom = PennyTheme.spacing.s10),
        ) {
            BasicText(
                if (on) "$name ✓" else name,
                style = PennyTheme.type.s12.medium(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            BasicText(
                stringResource(copy.description),
                style = PennyTheme.type.s95.colored(current.muted),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
        }
    }
}
