package app.pennypulse.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.IconTokens
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.pennyBorder
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.repo.IconRenderer

/**
 * Turns a stored `pack:name` token into something drawable using the rows of `icon_pack` + `icon_asset` (ADR-10).
 * An unknown token renders as `tabler:dots` (S-CA-12): a missing or retired icon never crashes a screen.
 */
class IconResolver(choices: List<IconChoice>) {
    private val byToken = choices.associateBy { it.token }

    fun resolve(token: String): IconChoice? = byToken[token] ?: byToken[FALLBACK_TOKEN]

    companion object {
        const val FALLBACK_TOKEN = "tabler:dots"
        val Empty = IconResolver(emptyList())
    }
}

val LocalIconResolver = compositionLocalOf { IconResolver.Empty }

@Composable
fun ProvideIcons(
    resolver: IconResolver,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalIconResolver provides resolver, content = content)

/** Draws a category or account icon from its token, whatever pack it belongs to. */
@Composable
fun TokenIcon(
    token: String,
    modifier: Modifier = Modifier,
    size: Dp = 17.dp,
    tint: Color = PennyTheme.colors.mutedBright,
    contentDescription: String? = null,
) {
    val choice = LocalIconResolver.current.resolve(token)
    when (choice?.renderer) {
        IconRenderer.Unicode -> {
            val sp = with(LocalDensity.current) { size.toSp() }
            BasicText(
                choice.renderValue,
                modifier = modifier.size(size),
                style = PennyTheme.type.s16.copy(fontSize = sp, lineHeight = sp, textAlign = TextAlign.Center),
                softWrap = false,
            )
        }
        // GlyphFont, ImageUrl (not shipped in Phase 1) and an unresolved catalogue all land on a Tabler glyph.
        else -> TablerIcon(choice?.renderValue ?: IconTokens.FALLBACK, modifier, size, tint, contentDescription)
    }
}

/**
 * The icon picker of the P7 dialogs (S-CA-12, P7 §0.4): `.searchbox`, then `.iconrow` — two rows of 46dp icons, 8dp apart, that
 * scroll sideways (`LazyHorizontalGrid(rows = 2)`). The choices come pre-filtered (search, kind, enabled, min build) from the
 * repository; with none, "No icon matches “q”".
 */
@Composable
fun IconPicker(
    query: String,
    onQueryChange: (String) -> Unit,
    choices: List<IconChoice>,
    selectedToken: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.ui_search_icons_hint),
) {
    Column(modifier.fillMaxWidth()) {
        DialogInput(
            query,
            onQueryChange,
            contentDescription = stringResource(R.string.ui_search_icons),
            placeholder = placeholder,
            glyph = "search",
            modifier = Modifier.padding(bottom = PennyTheme.spacing.s10),
        )
        Box(Modifier.fillMaxWidth().height(ICON_ROW_HEIGHT), contentAlignment = Alignment.CenterStart) {
            if (choices.isEmpty()) {
                BasicText(
                    stringResource(R.string.ui_no_icon_match, query.trim()),
                    style = PennyTheme.type.s115.copy(color = PennyTheme.colors.mutedDim),
                    modifier = Modifier.padding(horizontal = PennyTheme.spacing.s4),
                )
            } else {
                LazyHorizontalGrid(
                    rows = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = PennyTheme.spacing.s2,
                        end = PennyTheme.spacing.s2,
                        top = PennyTheme.spacing.s2,
                        bottom = PennyTheme.spacing.s6,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
                    verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8),
                ) {
                    items(choices, key = { it.token }) { IconCell(it, it.token == selectedToken) { onSelect(it.token) } }
                }
            }
        }
    }
}

/** Two 46dp rows, the 8dp gap and the row's 2dp / 6dp padding. */
private val ICON_ROW_HEIGHT = 108.dp

@Composable
private fun IconCell(choice: IconChoice, selected: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r12)
    Box(
        Modifier.size(46.dp)
            .background(if (selected) c.accent else c.bg, shape)
            .pennyBorder(if (selected) c.accent else c.hairline, shape)
            .clickable(
                interactionSource = remember {
                    MutableInteractionSource()
                },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                this.selected = selected
                contentDescription = choice.label
            },
        contentAlignment = Alignment.Center,
    ) {
        TokenIcon(choice.token, size = 19.dp, tint = if (selected) c.onAccent else c.muted)
    }
}
