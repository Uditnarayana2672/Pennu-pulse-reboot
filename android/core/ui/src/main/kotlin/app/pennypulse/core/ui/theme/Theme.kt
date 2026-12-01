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
import androidx.compose.ui.graphics.lerp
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
import app.pennypulse.domain.theme.ThemeId
import kotlin.math.roundToInt

/*
 * The single source of every colour, radius, size and spacing in the app (CLAUDE.md rule 7). Values come from
 * design/tokens.md, extracted mechanically from design/Penny_Pulse.html. Nothing in :feature:* may contain a
 * literal Color(0x…), a corner radius, a font size or a hairline width.
 */

@Immutable
data class PennyColors(
    val themeId: ThemeId = ThemeId.MIDNIGHT,
    val isDark: Boolean = true,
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
    /** The standard 0.5px border (comp `--line`). */
    val hairline: Color = Color(0x17FFFFFF),
    /** .12 chip border and frame border. */
    val hairlineMedium: Color = Color(0x1FFFFFFF),
    /** .14 sheet top border, secondary button border. */
    val hairlineStrong: Color = Color(0x24FFFFFF),
    /** .18 dashed "Others" tile border. */
    val hairlineDashed: Color = Color(0x2EFFFFFF),
    /** Row separators (comp `--divider`). */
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
    // Roles introduced by the four-theme comp.
    val track: Color = Color(0x12FFFFFF),
    val accent: Color = Color(0xFFF2F2F3),
    val onAccent: Color = Color(0xFF0E0E10),
    val c1: Color = Color(0xFF3987E5),
    val c2: Color = Color(0xFFD95926),
    val c3: Color = Color(0xFF199E70),
    val c4: Color = Color(0xFFC98500),
    val pos: Color = Color(0xFF4EC16A),
    val neg: Color = Color(0xFFE66767),
    val ok: Color = Color(0xFF3FBF7F),
    val warn: Color = Color(0xFFE8A53A),
    val bad: Color = Color(0xFFE5604F),
    val grid: Color = Color(0xFF2C2C2A),
    val axis: Color = Color(0xFF383835),
    /**
     * Categorical chart colours d1..d9: eight distinct hues tuned per theme, so neighbouring slices never blend (Udit,
     * 18 Nov 2026, replacing the comp's single-hue ramps). The last entry is the grey "Other" slice.
     */
    val donut: List<Color> = PennyPalettes.midnight.donut,
    /** Heat ramp h1..h5, lightest intensity first. */
    val heat: List<Color> = PennyPalettes.midnight.heat,
    val shadow: Color = Color(0x73000000),
    /** The P7 sheets' and dialogs' backdrop (`.ov-bg`: rgba(0,0,0,.55)), the same in every theme. */
    val scrim: Color = Color(0x8C000000),
    /** Text on a filled `bad` button (`.btn-danger`: #fff), the same in every theme. */
    val onBad: Color = Color.White,
    /** The second square on this theme's Appearance card (the comp's `THEMES[].s`): the surface, except Lilac's lilac. */
    val swatch: Color = surface,
    // THEME.md §2.2, the AI and overlay tokens (step 5). `hi` is the only colour that means "AI is doing this"; `signal` is a fill, never
    // body text on a light theme; [aiScrim] is the see-through layer over the last page (`--scrim` in the comp; [scrim] is the sheets').
    val soft: Color = Color(0xFF26272D),
    val onSoft: Color = Color(0xFFF2F2F3),
    val hi: Color = Color(0xFF86B6EF),
    val signal: Color = Color(0xFFE8A53A),
    val aiScrim: Color = Color(0x9E08080A),
    /** Text on a signal fill (the To review count): the comp's #121212 in every theme. */
    val onSignal: Color = Color(0xFF121212),
)

/**
 * Penny's mark in one theme (Udit's design "Penny AI CFO mark", 30 Nov 2026). The picture's own navy, jade and milky tones are
 * mapped onto these colours; [recolor] is false where the picture's colours are kept as they are.
 */
@Immutable
data class OrbPalette(val deep: Color, val mid: Color, val vein: Color, val base: Color, val aura: Color, val light: Color, val recolor: Boolean)

object OrbPalettes {
    fun of(id: ThemeId): OrbPalette = when (id) {
        ThemeId.MIDNIGHT -> orb(0xFF021A42, 0xFF04407E, 0xFF0BA597, 0xFF2FE0AE, 0xFF4080FF, 0xFFB9E6DC, recolor = false)
        ThemeId.DAYLIGHT -> orb(0xFF06183A, 0xFF123E86, 0xFF2384C8, 0xFF7FD0F2, 0xFF2A78D6, 0xFFDCEEFF)
        ThemeId.PARCHMENT -> orb(0xFF24100A, 0xFF5A2614, 0xFFB5552A, 0xFFE8A868, 0xFFC4521F, 0xFFF5E4D0)
        ThemeId.ROYAL -> orb(0xFF1A0705, 0xFF4A1410, 0xFFB8522A, 0xFFE6AE52, 0xFFEF9A72, 0xFFF2DCBF)
        ThemeId.LILAC -> orb(0xFF120B33, 0xFF2E2270, 0xFF6E58C8, 0xFFB9A2F0, 0xFF8B66DD, 0xFFEFE6FF)
    }

    private fun orb(deep: Long, mid: Long, vein: Long, base: Long, aura: Long, light: Long, recolor: Boolean = true) =
        OrbPalette(Color(deep), Color(mid), Color(vein), Color(base), Color(aura), Color(light), recolor)
}

/** The comp's five theme blocks, ported 1:1 from `:root[data-theme=…]` in design/reference/Penny_Pulse.html. */
object PennyPalettes {
    fun of(id: ThemeId): PennyColors =
        when (id) {
            ThemeId.MIDNIGHT -> midnight
            ThemeId.DAYLIGHT -> daylight
            ThemeId.PARCHMENT -> parchment
            ThemeId.ROYAL -> royal
            ThemeId.LILAC -> lilac
        }

    /**
     * Builds the roles the older screens already use from the comp's tokens: tints are the theme's own ink at the comp's alphas,
     * so a theme only has to state its palette once.
     */
    @Suppress("LongParameterList")
    private fun palette(
        id: ThemeId,
        dark: Boolean,
        bg: Long,
        surf: Long,
        raised: Long,
        ink: Long,
        muted: Long,
        dim: Long,
        line: Long,
        track: Long,
        accent: Long,
        onAccent: Long,
        c: List<Long>,
        pos: Long,
        neg: Long,
        sem: List<Long>,
        grid: Long,
        axis: Long,
        d: List<Long>,
        h: List<Long>,
        shadow: Long,
        divider: Long,
        swatch: Long = surf,
        ai: List<Long>,
    ): PennyColors {
        val inkC = Color(ink)
        val bgC = Color(bg)
        return PennyColors(
            themeId = id,
            isDark = dark,
            bg = bgC,
            bgDeep = if (dark) lerp(bgC, Color.Black, 0.43f) else bgC,
            surface = Color(surf),
            surfaceRaised = Color(raised),
            ink = inkC,
            inkOnFill = Color(onAccent),
            muted = Color(muted),
            mutedDim = Color(dim),
            mutedBright = lerp(Color(muted), inkC, 0.25f),
            dot = lerp(bgC, inkC, 0.15f),
            hairline = Color(line),
            hairlineMedium = inkC.copy(alpha = 0.12f),
            hairlineStrong = inkC.copy(alpha = 0.14f),
            hairlineDashed = inkC.copy(alpha = 0.18f),
            divider = Color(divider),
            dividerSoft = inkC.copy(alpha = 0.07f),
            fillSubtle = inkC.copy(alpha = 0.05f),
            fillSelected = inkC.copy(alpha = 0.06f),
            fillSelectedStrong = inkC.copy(alpha = 0.07f),
            handle = inkC.copy(alpha = 0.16f),
            paceMarker = inkC.copy(alpha = 0.55f),
            overlay = Color(0xA8040406),
            track = Color(track),
            accent = Color(accent),
            onAccent = Color(onAccent),
            c1 = Color(c[0]),
            c2 = Color(c[1]),
            c3 = Color(c[2]),
            c4 = Color(c[3]),
            pos = Color(pos),
            neg = Color(neg),
            ok = Color(sem[0]),
            warn = Color(sem[1]),
            bad = Color(sem[2]),
            grid = Color(grid),
            axis = Color(axis),
            donut = d.map(::Color),
            heat = h.map(::Color),
            shadow = Color(shadow),
            swatch = Color(swatch),
            soft = Color(ai[0]),
            onSoft = Color(ai[1]),
            hi = Color(ai[2]),
            signal = Color(ai[3]),
            aiScrim = Color(ai[4]),
        )
    }

    val midnight: PennyColors by lazy {
        palette(
            ThemeId.MIDNIGHT, dark = true,
            bg = 0xFF0E0E10, surf = 0xFF17181A, raised = 0xFF22242A,
            ink = 0xFFF2F2F3, muted = 0xFF8E9099, dim = 0xFF6E7076,
            line = 0x17FFFFFF, track = 0x12FFFFFF, divider = 0x0FFFFFFF,
            accent = 0xFFF2F2F3, onAccent = 0xFF0E0E10,
            c = listOf(0xFF3987E5, 0xFFD95926, 0xFF199E70, 0xFFC98500),
            pos = 0xFF4EC16A, neg = 0xFFE66767,
            sem = listOf(0xFF3FBF7F, 0xFFE8A53A, 0xFFE5604F),
            grid = 0xFF2C2C2A, axis = 0xFF383835,
            d = listOf(0xFF5B9CF0, 0xFFF08A4B, 0xFF3FBF7F, 0xFFE5C24A, 0xFFB07CEB, 0xFFE5677E, 0xFF3EC3C9, 0xFFA3B85A, 0xFF6E7076),
            h = listOf(0xFF0D366B, 0xFF184F95, 0xFF256ABF, 0xFF3987E5, 0xFF86B6EF),
            shadow = 0x73000000,
            ai = listOf(0xFF26272D, 0xFFF2F2F3, 0xFF86B6EF, 0xFFE8A53A, 0x9E08080A),
        )
    }
    val daylight: PennyColors by lazy {
        palette(
            ThemeId.DAYLIGHT, dark = false,
            bg = 0xFFF2EFE9, surf = 0xFFFAF8F4, raised = 0xFFFFFFFF,
            ink = 0xFF1C1B19, muted = 0xFF6B6862, dim = 0xFF918D85,
            line = 0x1C1C1B19, track = 0x141C1B19, divider = 0x121C1B19,
            accent = 0xFF1C1B19, onAccent = 0xFFFAF8F4,
            c = listOf(0xFF2A78D6, 0xFFEB6834, 0xFF1BAF7A, 0xFFEDA100),
            pos = 0xFF0A7D0A, neg = 0xFFC23434,
            sem = listOf(0xFF2B9A5F, 0xFFD98A14, 0xFFC93C2B),
            grid = 0xFFE1E0D9, axis = 0xFFC3C2B7,
            d = listOf(0xFF2A78D6, 0xFFE2672B, 0xFF1E9C64, 0xFFD19A00, 0xFF8455D1, 0xFFD04462, 0xFF1A9AA6, 0xFF7A8F2A, 0xFF918D85),
            h = listOf(0xFFCDE2FB, 0xFF9EC5F4, 0xFF6DA7EC, 0xFF2A78D6, 0xFF104281),
            shadow = 0x1A1C1B19,
            ai = listOf(0xFFE6E1D7, 0xFF1C1B19, 0xFF2A78D6, 0xFFD98A14, 0xB8F2EFE9),
        )
    }
    val parchment: PennyColors by lazy {
        palette(
            ThemeId.PARCHMENT, dark = false,
            bg = 0xFFF0EDE4, surf = 0xFFFAF7F0, raised = 0xFFFFFDF8,
            ink = 0xFF2A211A, muted = 0xFF6B5E52, dim = 0xFF94877A,
            line = 0x1F2A211A, track = 0x172A211A, divider = 0x142A211A,
            // The clay was #C4521F (4.29:1 under the button text); #B34A1B reaches 5.02:1 (approved by Udit, 17 Nov 2026).
            accent = 0xFFB34A1B, onAccent = 0xFFFAF7F0,
            c = listOf(0xFFB34A1B, 0xFF018E6F, 0xFFB07D00, 0xFF8E3D7F),
            pos = 0xFF1C6B4A, neg = 0xFFB03A22,
            sem = listOf(0xFF2B9A5F, 0xFFD98A14, 0xFFC93C2B),
            grid = 0xFFE3DCCD, axis = 0xFFC8BEAA,
            d = listOf(0xFFB34A1B, 0xFF2E7D6B, 0xFFC98A12, 0xFF3D6BA8, 0xFF8E3D7F, 0xFF6B8E23, 0xFFC0607A, 0xFF3C9AB8, 0xFF94877A),
            h = listOf(0xFFF6E3D8, 0xFFEFCDB9, 0xFFE3A782, 0xFFD1773F, 0xFF8F3D13),
            shadow = 0x1A2A211A,
            ai = listOf(0xFFF2E0D3, 0xFF2A211A, 0xFFC4521F, 0xFFB07D00, 0xB8F0EDE4),
        )
    }
    val royal: PennyColors by lazy {
        palette(
            ThemeId.ROYAL, dark = true,
            bg = 0xFF15100C, surf = 0xFF221B15, raised = 0xFF2D241C,
            ink = 0xFFF2EBE1, muted = 0xFFA89683, dim = 0xFF7D6E5E,
            line = 0x1AF2EBE1, track = 0x14F2EBE1, divider = 0x12F2EBE1,
            accent = 0xFFE0703C, onAccent = 0xFF15100C,
            c = listOf(0xFFE0703C, 0xFF009E8D, 0xFFBF870F, 0xFFC06AAE),
            pos = 0xFF4FBF9A, neg = 0xFFEC8A6A,
            sem = listOf(0xFF3FBF7F, 0xFFE8A53A, 0xFFE5604F),
            grid = 0xFF352B22, axis = 0xFF42352A,
            d = listOf(0xFFE0703C, 0xFF4FBFA8, 0xFFE8C15A, 0xFF7EA6E8, 0xFFC77DBA, 0xFF9CCB6A, 0xFFE57A9A, 0xFF5FB3D9, 0xFF7D6E5E),
            h = listOf(0xFF4A2410, 0xFF6E3617, 0xFF9A4B1E, 0xFFC45C24, 0xFFEF9A72),
            shadow = 0x80000000,
            ai = listOf(0xFF3A2C22, 0xFFF2EBE1, 0xFFEF9A72, 0xFFD9A441, 0xA815100C),
        )
    }

    /**
     * THEME E, Lilac (P8 part H): THEME.md §2.1 and `:root[data-theme="lilac"]` in design/Penny_Pulse_Themes.html, which agree on
     * every value. Cream canvas, white paper, ink text, cobalt for every action, lilac only for AI and soft highlights.
     */
    val lilac: PennyColors by lazy {
        palette(
            ThemeId.LILAC, dark = false,
            bg = 0xFFFBF8EE, surf = 0xFFFFFFFF, raised = 0xFFF3EEE2,
            ink = 0xFF121212, muted = 0xFF5E5A52, dim = 0xFF8D887D,
            line = 0x1A121212, track = 0x12121212, divider = 0x12121212,
            accent = 0xFF1D3FD6, onAccent = 0xFFFFFFFF,
            c = listOf(0xFF1D3FD6, 0xFFD9A400, 0xFF1F7A4C, 0xFF8E62D4),
            pos = 0xFF1F7A4C, neg = 0xFFC2412D,
            sem = listOf(0xFF1F7A4C, 0xFF9A6B00, 0xFFC2412D),
            grid = 0xFFE7E1D3, axis = 0xFFD6CFBF,
            d = listOf(0xFF1D3FD6, 0xFF8E62D4, 0xFFE0A100, 0xFF1F7A4C, 0xFFE0567A, 0xFF19A3B5, 0xFFE86F2C, 0xFF7C8C2A, 0xFF8D887D),
            h = listOf(0xFFF1EBFB, 0xFFDCC8F7, 0xFFB490E8, 0xFF7E5BC4, 0xFF3B2470),
            shadow = 0x14121212,
            ai = listOf(0xFFE7D6FB, 0xFF2A1B47, 0xFF5B3D8F, 0xFFF5C842, 0xB2FBF8EE),
            swatch = 0xFFE7D6FB,
        )
    }
}

/** Corner radii in dp (the comp's px). 10 and 99 (pill) dominate. */
@Immutable
data class PennyRadii(
    val r4: Dp = 4.dp,
    val r6: Dp = 6.dp,
    val r7: Dp = 7.dp,
    val r8: Dp = 8.dp,
    val r9: Dp = 9.dp,
    val r10: Dp = 10.dp,
    val r11: Dp = 11.dp,
    val r12: Dp = 12.dp,
    val r13: Dp = 13.dp,
    val r14: Dp = 14.dp,
    val r16: Dp = 16.dp,
    val r18: Dp = 18.dp,
    val r20: Dp = 20.dp,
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
    val s15: Dp = 15.dp,
    val s16: Dp = 16.dp,
    val s18: Dp = 18.dp,
    val s20: Dp = 20.dp,
    val s21: Dp = 21.dp,
    val s22: Dp = 22.dp,
    val s24: Dp = 24.dp,
    val s26: Dp = 26.dp,
    /** Horizontal screen padding. */
    val screen: Dp = 16.dp,
)

/** The 0.5px border of the comp, as a density-independent hairline. Never use 1.dp for a card border. */
val HairlineWidth: Dp = Dp.Hairline

/** The 1px accent outline of the Analysis pane picker. */
val AccentBorderWidth: Dp = 1.dp

/** The 1.5px selected-state border of the theme picker cards, and of a required field left empty (P7). */
val SelectedBorderWidth: Dp = 1.5.dp

private val InstrumentSans =
    FontFamily(
        Font(R.font.instrument_sans, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.instrument_sans, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.instrument_sans, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    )

private val Fraunces =
    FontFamily(
        Font(R.font.fraunces, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
        Font(R.font.fraunces, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.fraunces, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    )

private const val LINE_HEIGHT_RATIO = 1.22f

/** One TextStyle per size step used in the comp (px -> sp). Weight defaults to 400; use [medium] / [semibold]. */
@Immutable
class PennyTypography internal constructor(private val c: PennyColors) {
    /** Fraunces in Parchment and Royal, Instrument Sans elsewhere (Midnight, Daylight, Lilac; THEME.md §3): headings and the wordmark only. */
    val headingFamily: FontFamily =
        if (c.themeId == ThemeId.PARCHMENT || c.themeId == ThemeId.ROYAL) Fraunces else InstrumentSans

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

    val s9 = s(9f)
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
    val s145 = s(14.5f)
    val s15 = s(15f)
    val s16 = s(16f)
    val s17 = s(17f)
    val s18 = s(18f)
    val s19 = s(19f)
    val s20 = s(20f)
    val s22 = s(22f)
    val s24 = s(24f)
    val s26 = s(26f)
    val s34 = s(34f, -0.02f)
    val s36 = s(36f, -0.02f)
    val s38 = s(38f, -0.02f)
    val s42 = s(42f, -0.03f)
    val s44 = s(44f, -0.03f)
    val s52 = s(52f, -0.03f)

    /** Uppercase section label: 10.5px, .06em tracking, muted. */
    val label = s(10.5f, 0.06f).copy(color = c.mutedDim)

    /** Chip / tag text: 10.5px, 500, .04–.05em. */
    val chip = s(10.5f, 0.04f).copy(fontWeight = FontWeight.Medium)
    val tag = s(10.5f, 0.05f).copy(fontWeight = FontWeight.Medium)

    /** The status pill of the four-theme comp: 9.5px, 500, .05em. */
    val pill = s(9.5f, 0.05f).copy(fontWeight = FontWeight.Medium)

    /** The hero "safe to spend" figure: 52px, 500, -.03em, line-height 1.05. */
    val hero = s(52f, -0.03f, 54.6.sp).copy(fontWeight = FontWeight.Medium)
}

/** Applies the theme's heading family (Fraunces in Parchment and Royal) to a style from [PennyTypography]. */
fun TextStyle.heading(family: FontFamily): TextStyle = copy(fontFamily = family)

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

/** [themeId] picks one of the five comp palettes; the choice is stored by the app and never follows the system setting. */
@Composable
fun PennyTheme(
    themeId: ThemeId = ThemeId.MIDNIGHT,
    colors: PennyColors = PennyPalettes.of(themeId),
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
