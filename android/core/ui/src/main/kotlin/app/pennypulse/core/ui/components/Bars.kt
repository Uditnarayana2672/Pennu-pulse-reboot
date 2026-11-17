package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.pennypulse.core.ui.theme.BorderSpace
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored

/**
 * The comp's `.topbar`: `surface` fill, 0.5px hairline underneath, 13dp / 14dp padding, content centred vertically.
 * It runs under the status bar so there is no band of page colour above it.
 */
@Composable
fun PennyHeaderBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val c = PennyTheme.colors
    Row(
        modifier.fillMaxWidth().background(c.surface).statusBarsPadding()
            .drawBehind {
                val w = BorderSpace.toPx()
                drawLine(c.hairline, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
            }
            .padding(start = PennyTheme.spacing.s14, end = PennyTheme.spacing.s14, top = PennyTheme.spacing.s13, bottom = PennyTheme.spacing.s13 + BorderSpace),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        content = content,
    )
}

/** The 38dp icon button of the comp. Its touch target is 48dp and overflows the layout box, so the bar keeps the comp's height. */
@Composable
fun HeaderChevron(
    glyph: String,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = PennyTheme.colors
    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.requiredSize(48.dp).clickable(enabled = enabled, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            Chevron(glyph == "chevron-left", if (enabled) c.muted else c.dot, description)
        }
    }
}

/** The comp's chevron path (`M15 5l-7 7 7 7` in a 24 viewBox) at 17dp with a 1.8 stroke, so it sits exactly where the comp's does. */
@Composable
private fun Chevron(
    left: Boolean,
    color: Color,
    description: String,
) {
    Canvas(Modifier.size(17.dp).semantics { contentDescription = description }) {
        val u = size.width / CHEVRON_VIEWBOX
        val x = if (left) floatArrayOf(15f, 8f, 15f) else floatArrayOf(9f, 16f, 9f)
        val path = Path().apply {
            moveTo(x[0] * u, 5f * u)
            lineTo(x[1] * u, 12f * u)
            lineTo(x[2] * u, 19f * u)
        }
        drawPath(path, color, style = Stroke(CHEVRON_STROKE * u))
    }
}

private const val CHEVRON_VIEWBOX = 24f
private const val CHEVRON_STROKE = 1.8f

/** ‹ label › : previous and next period around a centred label. [labelWidth] is the comp's `min-width`. */
@Composable
fun PeriodNavigator(
    label: String,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    previousDescription: String,
    nextDescription: String,
    modifier: Modifier = Modifier,
    labelStyle: TextStyle = PennyTheme.type.s12.colored(PennyTheme.colors.muted),
    labelWidth: Dp = 98.dp,
    spread: Boolean = false,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (spread) Arrangement.SpaceBetween else Arrangement.Start) {
        HeaderChevron("chevron-left", previousDescription, hasPrevious, onPrevious)
        BasicText(label, style = labelStyle.copy(textAlign = TextAlign.Center), modifier = Modifier.widthIn(min = labelWidth), maxLines = 1, softWrap = false)
        HeaderChevron("chevron-right", nextDescription, hasNext, onNext)
    }
}

/** Sentence-case section heading of the Budget page: 11.5sp medium. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    BasicText(text, style = PennyTheme.type.s115.copy(fontWeight = FontWeight.Medium), modifier = modifier)
}

/** One of the three figures of a stat strip: a 9.5px caps label over a 14.5px medium value. */
@Composable
fun StatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = PennyTheme.colors.ink,
) {
    Column(modifier) {
        BasicText(
            label.uppercase(java.util.Locale.ROOT),
            style = PennyTheme.type.s95.copy(letterSpacing = STAT_TRACKING.em).colored(PennyTheme.colors.muted),
            maxLines = 1,
        )
        BasicText(
            value,
            style = PennyTheme.type.s145.copy(fontWeight = FontWeight.Medium).colored(valueColor),
            modifier = Modifier.padding(top = PennyTheme.spacing.s4),
            maxLines = 1,
        )
    }
}

private const val STAT_TRACKING = 0.07f

/** The 0.5px, 26dp rule between stat cells. */
@Composable
fun StatDivider() {
    Box(Modifier.width(BorderSpace).height(26.dp).background(PennyTheme.colors.hairline))
}

/** One figure of a [PennyStatHeader]. */
data class HeaderStat(val label: String, val value: String, val color: Color)

/**
 * The header of Records and Analysis: a `surface` bar holding the period navigator (label in the heading face), a strip of three
 * stats and an optional dim footer line. Wrap it in `CapFontScale` at the call site.
 */
@Composable
fun PennyStatHeader(
    periodLabel: String,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    previousDescription: String,
    nextDescription: String,
    stats: List<HeaderStat>,
    modifier: Modifier = Modifier,
    footer: String? = null,
    /** Below the footer, e.g. the Records filter chips (`.fchips`, margin-top 11). */
    below: (@Composable () -> Unit)? = null,
) {
    val c = PennyTheme.colors
    Column(
        modifier.fillMaxWidth().background(c.surface).statusBarsPadding()
            .drawBehind {
                val w = BorderSpace.toPx()
                drawLine(c.hairline, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
            }
            .padding(start = PennyTheme.spacing.s14, end = PennyTheme.spacing.s14, top = PennyTheme.spacing.s13, bottom = PennyTheme.spacing.s13 + BorderSpace),
    ) {
        PeriodNavigator(
            label = periodLabel,
            hasPrevious = hasPrevious,
            hasNext = hasNext,
            onPrevious = onPrevious,
            onNext = onNext,
            previousDescription = previousDescription,
            nextDescription = nextDescription,
            modifier = Modifier.fillMaxWidth(),
            labelStyle = PennyTheme.type.s14.copy(fontWeight = FontWeight.Medium, fontFamily = PennyTheme.type.headingFamily).colored(c.ink),
            labelWidth = 120.dp,
            spread = true,
        )
        Row(
            Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10),
        ) {
            stats.forEachIndexed { i, stat ->
                if (i > 0) StatDivider()
                StatCell(stat.label, stat.value, Modifier.weight(1f), stat.color)
            }
        }
        if (footer != null) {
            BasicText(footer, style = PennyTheme.type.s105.colored(c.mutedDim), modifier = Modifier.padding(top = PennyTheme.spacing.s10))
        }
        if (below != null) Box(Modifier.padding(top = PennyTheme.spacing.s11)) { below() }
    }
}

/**
 * The comp's `.seg`: a [track]-coloured (`bg`; `surface` in the logger's top bar), radius-11 track with 3dp padding holding 2dp-spaced
 * options; the selected one is raised (`surfaceRaised`, radius 9) and the others are `mutedDim`. Each option's touch target is 48dp
 * tall and overflows the track.
 */
@Composable
fun Segmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    track: Color = PennyTheme.colors.bg,
) {
    val c = PennyTheme.colors
    Row(
        modifier.background(track, androidx.compose.foundation.shape.RoundedCornerShape(PennyTheme.radii.r11)).padding(PennyTheme.spacing.s3),
        horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s2),
    ) {
        options.forEachIndexed { i, text ->
            val on = i == selected
            // The visible pill is 32dp tall like the comp's; its 48dp touch target (the clickable node) overflows the track.
            Box(Modifier.height(SEG_HEIGHT), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.requiredHeight(48.dp).wrapContentWidth().clickable(role = Role.Tab, onClick = { onSelect(i) })
                        .semantics { contentDescription = text },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.background(
                            if (on) c.surfaceRaised else Color.Transparent,
                            androidx.compose.foundation.shape.RoundedCornerShape(PennyTheme.radii.r9),
                        )
                            .padding(horizontal = PennyTheme.spacing.s13, vertical = PennyTheme.spacing.s7),
                    ) {
                        BasicText(text, style = PennyTheme.type.s125.colored(if (on) c.ink else c.mutedDim), maxLines = 1)
                    }
                }
            }
        }
    }
}

private val SEG_HEIGHT = 32.dp
