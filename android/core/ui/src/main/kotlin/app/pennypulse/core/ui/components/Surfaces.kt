package app.pennypulse.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.BorderSpace
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.TablerIcon
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.core.ui.theme.pennyBorder

/** Card: `surface` fill, 0.5px hairline, radius 14 (16 for the large ones). */
@Composable
fun PennyCard(
    modifier: Modifier = Modifier,
    radius: Dp = PennyTheme.radii.r14,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Box(modifier.background(PennyTheme.colors.surface, shape).pennyBorder(PennyTheme.colors.hairline, shape)) { content() }
}

/** One-pixel-half row divider (`border-top: 0.5px solid rgba(255,255,255,.06)`), optionally inset from the start. */
@Composable
fun RowDivider(
    modifier: Modifier = Modifier,
    inset: Dp = 0.dp,
    color: Color = PennyTheme.colors.divider,
) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = inset)
            .height(BorderSpace)
            .background(color),
    )
}

/** Rounded tile that holds a glyph: 36px / radius 11 in sheet headers; also used at other sizes by list rows. */
@Composable
fun IconTile(
    glyph: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    radius: Dp = PennyTheme.radii.r11,
    glyphSize: Dp = 18.dp,
    background: Color = PennyTheme.colors.surfaceRaised,
    tint: Color = PennyTheme.colors.mutedBright,
    contentDescription: String? = null,
    content: (@Composable () -> Unit)? = null,
) {
    Box(modifier.size(size).background(background, RoundedCornerShape(radius)), contentAlignment = Alignment.Center) {
        if (content != null) content() else TablerIcon(glyph, size = glyphSize, tint = tint, contentDescription = contentDescription)
    }
}

enum class ButtonStyle { Primary, Secondary }

/** Pages use 14px padding / 15sp (the + page save); sheets use 13px / 14sp (Save category, Save limit, Merge). */
enum class ButtonSize { Regular, Compact }

/** Full-width action button: ink fill / disabled `fillSubtle`; radius 10, 14px padding, 15sp medium. */
@Composable
fun PennyButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: ButtonStyle = ButtonStyle.Primary,
    size: ButtonSize = ButtonSize.Regular,
) {
    val c = PennyTheme.colors
    val shape = RoundedCornerShape(PennyTheme.radii.r10)
    val (bg, fg, border) =
        when {
            style == ButtonStyle.Secondary -> Triple(Color.Transparent, c.mutedBright, c.hairlineStrong)
            enabled -> Triple(c.ink, c.inkOnFill, c.ink)
            else -> Triple(c.fillSubtle, c.mutedDim, c.hairline)
        }
    Box(
        modifier
            .heightIn(min = 48.dp) // S-NF-3: the comp's 43-46dp buttons are lifted to the 48dp minimum touch target
            .background(bg, shape)
            .pennyBorder(border, shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource =
                remember {
                    MutableInteractionSource()
                },
                indication = null,
                onClick = onClick,
            ).padding(if (size == ButtonSize.Regular) PennyTheme.spacing.s14 else PennyTheme.spacing.s13),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            style =
            (if (size == ButtonSize.Regular) PennyTheme.type.s15 else PennyTheme.type.s14)
                .medium()
                .colored(fg),
        )
    }
}

/**
 * The bottom sheet of the comp: scrim `overlay`, panel `bg` with a 0.5px `hairlineStrong` top border, top radius 22,
 * a 34x3 grab handle, content capped at 86% of the screen height. (The comp's 40px bottom radius belongs to its phone
 * frame, not to the sheet, so the panel runs square to the screen edge on a device.)
 */
@Composable
fun PennySheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    TourBlocker()
    val c = PennyTheme.colors
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.86f
    val dismissLabel = stringResource(R.string.ui_dismiss)
    val panelShape = RoundedCornerShape(topStart = PennyTheme.radii.r22, topEnd = PennyTheme.radii.r22)
    Box(
        Modifier.fillMaxSize().background(c.overlay).clickable(
            interactionSource =
            remember {
                MutableInteractionSource()
            },
            indication = null,
            onClick = onDismiss,
        ).semantics { contentDescription = dismissLabel },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .background(c.bg, panelShape)
                .pennyBorder(c.hairlineStrong, panelShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {})
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.Top,
        ) {
            SheetHandle()
            content()
        }
    }
}

@Composable
fun SheetHandle() {
    Box(
        Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s16, bottom = PennyTheme.spacing.s12),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(
                    34.dp,
                ).size(width = 34.dp, height = 3.dp)
                .background(PennyTheme.colors.handle, RoundedCornerShape(PennyTheme.radii.pill)),
        )
    }
}

/** Header row of a sheet: icon tile, title (15sp medium) and a muted subtitle (11sp). */
@Composable
fun SheetHeader(
    glyph: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = PennyTheme.spacing.s20).padding(bottom = PennyTheme.spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s11),
    ) {
        IconTile(glyph)
        Column(Modifier.weight(1f)) {
            BasicText(title, style = PennyTheme.type.s15.medium())
            BasicText(
                subtitle,
                style = PennyTheme.type.s11.colored(PennyTheme.colors.mutedDim),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
            )
        }
    }
    RowDivider(color = PennyTheme.colors.dividerSoft)
}
