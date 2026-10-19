package app.pennypulse.core.ui.theme

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.pennypulse.core.ui.R
import kotlin.math.roundToInt

/*
 * The single source of every colour, radius, size and spacing in the app (CLAUDE.md rule 7). Values come from
 * design/tokens.md, extracted mechanically from design/Penny_Pulse.html. Nothing in :feature:* may contain a
 * literal Color(0x…), a corner radius, a font size or a hairline width.
 */

@Immutable
data class PennyColors(
    val bg: Color = Color(0xFF0E0E10),
    val bgDeep: Color = Color(0xFF08080A),
    val surface: Color = Color(0xFF17181A),
    val surfaceRaised: Color = Color(0xFF22242A),
    val ink: Color = Color(0xFFF2F2F3),
    val inkOnFill: Color = Color(0xFF0E0E10),
    val muted: Color = Color(0xFF8E9099),
    val mutedDim: Color = Color(0xFF6E7076),
    val mutedBright: Color = Color(0xFFA8AAB0),
    val dot: Color = Color(0xFF3A3B40),
    /** rgba(255,255,255,.09): the standard 0.5px border. */
    val hairline: Color = Color(0x17FFFFFF),
    /** .12 chip border and frame border. */
    val hairlineMedium: Color = Color(0x1FFFFFFF),
    /** .14 sheet top border, secondary button border. */
    val hairlineStrong: Color = Color(0x24FFFFFF),
    /** .18 dashed "Others" tile border. */
    val hairlineDashed: Color = Color(0x2EFFFFFF),
    /** .06 row separators. */
    val divider: Color = Color(0x0FFFFFFF),
    /** .07 header / nav separators. */
    val dividerSoft: Color = Color(0x12FFFFFF),
    /** .05 disabled button fill, tag fill. */
    val fillSubtle: Color = Color(0x0DFFFFFF),
    /** .06 selected row. */
    val fillSelected: Color = Color(0x0FFFFFFF),
    /** .07 selected row in merge target list. */
    val fillSelectedStrong: Color = Color(0x12FFFFFF),
    /** .16 sheet grab handle. */
    val handle: Color = Color(0x29FFFFFF),
    /** .5 pace marker. */
    val paceMarker: Color = Color(0x80FFFFFF),
    /** rgba(4,4,6,.66) sheet scrim. */
    val overlay: Color = Color(0xA8040406),
)

/** Corner radii in dp (the comp's px). 10 and 99 (pill) dominate. */
@Immutable
data class PennyRadii(
    val r7: Dp = 7.dp,
    val r8: Dp = 8.dp,
    val r9: Dp = 9.dp,
    val r10: Dp = 10.dp,
    val r11: Dp = 11.dp,
    val r12: Dp = 12.dp,
    val r13: Dp = 13.dp,
    val r14: Dp = 14.dp,
    val r16: Dp = 16.dp,
    val r22: Dp = 22.dp,
    val r40: Dp = 40.dp,
    val pill: Dp = 99.dp,
)

@Immutable
data class PennySpacing(
    val s1: Dp = 1.dp,
    val s2: Dp = 2.dp,
    val s3: Dp = 3.dp,
    val s4: Dp = 4.dp,
    val s5: Dp = 5.dp,
    val s6: Dp = 6.dp,
    val s7: Dp = 7.dp,
    val s8: Dp = 8.dp,
    val s9: Dp = 9.dp,
    val s10: Dp = 10.dp,
    val s11: Dp = 11.dp,
    val s12: Dp = 12.dp,
    val s13: Dp = 13.dp,
    val s14: Dp = 14.dp,
    val s16: Dp = 16.dp,
    val s18: Dp = 18.dp,
    val s20: Dp = 20.dp,
    val s22: Dp = 22.dp,
    val s24: Dp = 24.dp,
    val s26: Dp = 26.dp,
    /** Horizontal screen padding. */
    val screen: Dp = 16.dp,
)

/** The 0.5px border of the comp, as a density-independent hairline. Never use 1.dp for a card border. */
val HairlineWidth: Dp = Dp.Hairline

private val InstrumentSans =
    FontFamily(
        Font(R.font.instrument_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.instrument_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.instrument_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    )

private const val LINE_HEIGHT_RATIO = 1.22f

/** One TextStyle per size step used in the comp (px -> sp). Weight defaults to 400; use [medium] / [semibold]. */
@Immutable
class PennyTypography internal constructor(private val c: PennyColors) {
    private fun s(
        size: Float,
        spacingEm: Float = 0f,
        // CSS `line-height: normal` for Instrument Sans is (970 + 250) / 1000 = 1.22 of the font size; set explicitly so Android
        // lays text out on the comp's grid whatever metrics the platform would have picked.
        lineHeight: TextUnit = (size * LINE_HEIGHT_RATIO).sp,
    ) = TextStyle(
        fontFamily = InstrumentSans,
        fontWeight = FontWeight.Normal,
        fontSize = size.sp,
        letterSpacing = spacingEm.em,
        lineHeight = lineHeight,
        color = c.ink,
        fontFeatureSettings = "tnum", // the comp sets font-variant-numeric: tabular-nums
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Top, LineHeightStyle.Trim.None),
    )

    val s95 = s(9.5f)
    val s10 = s(10f)
    val s105 = s(10.5f)
    val s11 = s(11f)
    val s115 = s(11.5f)
    val s12 = s(12f)
    val s125 = s(12.5f)
    val s13 = s(13f)
    val s135 = s(13.5f)
    val s14 = s(14f)
    val s15 = s(15f)
    val s16 = s(16f)
    val s17 = s(17f)
    val s18 = s(18f)
    val s19 = s(19f)
    val s20 = s(20f)
    val s22 = s(22f)
    val s24 = s(24f)
    val s26 = s(26f)
    val s36 = s(36f, -0.02f)
    val s38 = s(38f, -0.02f)
    val s42 = s(42f, -0.03f)
    val s52 = s(52f, -0.03f)

    /** Uppercase section label: 10.5px, .06em tracking, muted. */
    val label = s(10.5f, 0.06f).copy(color = c.mutedDim)

    /** Chip / tag text: 10.5px, 500, .04–.05em. */
    val chip = s(10.5f, 0.04f).copy(fontWeight = FontWeight.Medium)
    val tag = s(10.5f, 0.05f).copy(fontWeight = FontWeight.Medium)

    /** The hero "safe to spend" figure: 52px, 500, -.03em, line-height 1.05. */
    val hero = s(52f, -0.03f, 54.6.sp).copy(fontWeight = FontWeight.Medium)
}

fun TextStyle.medium(): TextStyle = copy(fontWeight = FontWeight.Medium)

fun TextStyle.semibold(): TextStyle = copy(fontWeight = FontWeight.SemiBold)

fun TextStyle.colored(color: Color): TextStyle = copy(color = color)

/** Multi-line copy uses the comp's `line-height: 1.5`-style multiples of the font size instead of a literal sp value. */
fun TextStyle.leading(multiple: Float): TextStyle = copy(lineHeight = (fontSize.value * multiple).sp)

/**
 * The comp's `line-height: 1.05` on the big figures is tighter than the font's own 1.22. CSS centres the leading so the glyphs move up
 * with the box; Compose's explicit `lineHeight` keeps them at the top. This reproduces the CSS result: the box shrinks by the difference
 * and the text is lifted by half of it. Use on a `BasicText` styled with one of the `type` sizes.
 */
fun Modifier.tightLine(style: TextStyle, multiple: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val delta = (style.fontSize.toPx() * (LINE_HEIGHT_RATIO - multiple)).roundToInt()
    layout(placeable.width, placeable.height - delta) { placeable.place(0, -delta / 2) }
}

/**
 * Page chrome (headers, tab pills, summary figures) sits in fixed-height, single-line slots. At the largest system font scale it is
 * held at [max] so it stays readable instead of clipping; body content keeps the full scale (S-NF-3).
 */
@Composable
fun CapFontScale(max: Float = 1.3f, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, max)), content = content)
}

private val LocalColors = staticCompositionLocalOf { PennyColors() }
private val LocalRadii = staticCompositionLocalOf { PennyRadii() }
private val LocalSpacing = staticCompositionLocalOf { PennySpacing() }
private val LocalType = staticCompositionLocalOf { PennyTypography(PennyColors()) }

object PennyTheme {
    val colors: PennyColors
        @Composable @ReadOnlyComposable
        get() = LocalColors.current
    val radii: PennyRadii
        @Composable @ReadOnlyComposable
        get() = LocalRadii.current
    val spacing: PennySpacing
        @Composable @ReadOnlyComposable
        get() = LocalSpacing.current
    val type: PennyTypography
        @Composable @ReadOnlyComposable
        get() = LocalType.current
}

/** Dark only in Phase 1 (S-SE-4: the light token set lands in 1.1; `profile.theme` is stored already). */
@Composable
fun PennyTheme(
    colors: PennyColors = PennyColors(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalRadii provides PennyRadii(),
        LocalSpacing provides PennySpacing(),
        LocalType provides PennyTypography(colors),
        content = content,
    )
}

/** Half a CSS pixel, drawn as the 1px hairline at 2x. CSS borders take layout space; Compose's `border` does not. */
val BorderSpace: Dp = 0.5.dp

/**
 * The comp's 0.5px border in the given colour. It also reserves the border's space (0.5dp each side) like a CSS border,
 * so a bordered box ends up exactly as tall and wide as in the comp.
 */
fun Modifier.pennyBorder(color: Color, shape: Shape): Modifier = border(HairlineWidth, color, shape).padding(BorderSpace)
