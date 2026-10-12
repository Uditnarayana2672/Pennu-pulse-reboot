package app.pennypulse.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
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
 * The searchable icon grid (S-CA-12). Lazy, so a catalogue that grows from 63 to hundreds of rows stays smooth;
 * the choices come pre-filtered (search, kind, enabled, min build) from the repository.
 */
@Composable
fun IconPicker(
    query: String,
    onQueryChange: (String) -> Unit,
    choices: List<IconChoice>,
    selectedToken: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    gridHeight: Dp = 176.dp,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
        PennyTextField(
            query,
            onQueryChange,
            placeholder = stringResource(R.string.ui_search_icons_hint),
            contentDescription = stringResource(R.string.ui_search_icons),
            horizontalPadding = PennyTheme.spacing.s12,
            verticalPadding = PennyTheme.spacing.s9,
        )
        if (choices.isEmpty()) {
            Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
                BasicText(stringResource(R.string.ui_no_icon_match, query.trim()), style = PennyTheme.type.s12.copy(color = PennyTheme.colors.mutedDim))
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.FixedSize(40.dp), // 40px tiles with 6px gaps wrap exactly as the comp's flex-wrap does
                modifier = Modifier.fillMaxWidth().heightIn(max = gridHeight),
                horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
                verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6),
            ) {
                items(choices, key = { it.token }) { IconCell(it, it.token == selectedToken) { onSelect(it.token) } }
            }
        }
    }
}

@Composable
private fun IconCell(choice: IconChoice, selected: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r11)
    Box(
        Modifier.size(40.dp)
            .background(if (selected) c.ink else c.surface, shape)
            .pennyBorder(c.hairline, shape)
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
        TokenIcon(choice.token, size = 18.dp, tint = if (selected) c.inkOnFill else c.muted)
    }
}
