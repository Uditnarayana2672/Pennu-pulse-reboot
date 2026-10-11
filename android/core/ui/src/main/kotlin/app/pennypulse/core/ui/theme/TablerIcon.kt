package app.pennypulse.core.ui.theme

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R

private val TablerFamily = FontFamily(Font(R.font.tabler_icons))

/** `tabler:<name>` / `ti ti-<name>` / `<name>` all resolve to the glyph name; unknown names fall back to `dots` (S-CA-12). */
object IconTokens {
    const val FALLBACK = "dots"

    fun glyphName(tokenOrClass: String): String {
        val name = tokenOrClass.removePrefix("ti ti-").substringAfter(':')
        return if (TablerGlyphs.codepoints.containsKey(name)) name else FALLBACK
    }

    fun codepoint(tokenOrClass: String): String = String(Character.toChars(TablerGlyphs.codepoints.getValue(glyphName(tokenOrClass))))
}

/** An icon from the bundled Tabler glyph font, sized in dp like the comp's `font-size` on an `<i>`. */
@Composable
fun TablerIcon(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    tint: Color = PennyTheme.colors.mutedBright,
    contentDescription: String? = null,
) {
    val sp: TextUnit = with(LocalDensity.current) { size.toSp() }
    val a11y = if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier
    BasicText(
        text = IconTokens.codepoint(name),
        modifier = modifier.size(size).then(a11y),
        style =
        TextStyle(
            fontFamily = TablerFamily,
            fontSize = sp,
            color = tint,
            textAlign = TextAlign.Center,
            lineHeight = sp,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
        softWrap = false,
    )
}
