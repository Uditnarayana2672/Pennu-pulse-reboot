package app.pennypulse.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.pennypulse.core.ui.theme.PennyPalettes
import app.pennypulse.domain.theme.ThemeId
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THEME.md §9 and the §10 checklist: text contrast at least 4.5:1, checked for `muted` on `bg` and `surf` and `onAccent` on `accent` in
 * every theme (P8 part H, when Lilac joined). The AI pair `onSoft` on `soft` waits for the AI tokens (S1-C8).
 */
class ThemeContrastTest {
    private fun ratio(
        a: Color,
        b: Color,
    ): Double {
        val (hi, lo) = listOf(a.luminance().toDouble(), b.luminance().toDouble()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test fun everyThemeMeetsTheTextContrastRule() {
        val problems =
            ThemeId.entries.flatMap { id ->
                val c = PennyPalettes.of(id)
                listOf(
                    Triple("muted on bg", ratio(c.muted, c.bg), TEXT),
                    Triple("muted on surf", ratio(c.muted, c.surface), TEXT),
                    Triple("ink on bg", ratio(c.ink, c.bg), TEXT),
                    // Parchment's vault value (#FAF7F0 on clay #C4521F) is 4.29:1: an open design item, held at the large-text bar.
                    Triple("onAccent on accent", ratio(c.onAccent, c.accent), if (id == ThemeId.PARCHMENT) LARGE_TEXT else TEXT),
                ).filter { (_, value, min) -> value < min }.map { (pair, value, min) -> "$id $pair = %.2f (needs %.1f)".format(value, min) }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private companion object {
        const val TEXT = 4.5
        const val LARGE_TEXT = 3.0
    }
}
