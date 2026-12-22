package app.pennypulse.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.PennyMark
import app.pennypulse.core.ui.components.RouteChip
import app.pennypulse.core.ui.components.TracePanel
import app.pennypulse.core.ui.components.VisualCard
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualSpec
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The nine chart kinds, the trace and the CFO figure in all five themes (LLD 11, THEME.md §5). Invented test values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w780dp-h1500dp-xhdpi")
class VisualsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun pts(vararg v: Pair<String, Long>) = v.map { Point(it.first, it.second) }

    private fun spec(kind: VisualKind, unit: String = "INR", vararg series: Series) =
        VisualSpec(kind = kind, title = kind.name.lowercase().replaceFirstChar { it.uppercase() }, unit = unit, series = series.toList(), alt = "a")

    private val cats = pts("Alpha" to 420_000, "Bravo" to 260_000, "Charlie" to 180_000, "Delta" to 90_000, "Echo" to 60_000, "Other" to 40_000)
    private val specs = listOf(
        spec(VisualKind.STAT, "INR", Series("Saved", points = pts("x" to 1_250_000)), Series("vs last month", Series.ROLE_DELTA, points = pts("x" to 210_000))),
        spec(VisualKind.HBAR, "INR", Series("Spent", points = cats)),
        spec(VisualKind.VBAR, "INR", Series("Spent", points = pts("Jun" to 2_100_000, "Jul" to 2_600_000, "Aug" to 1_800_000))),
        spec(
            VisualKind.LINE,
            "INR",
            Series("This", points = pts("1" to 0, "2" to 50_000, "3" to 90_000, "4" to 160_000)),
            Series(
                "Last",
                points = pts(
                    "1" to 0,
                    "2" to 70_000,
                    "3" to 110_000,
                    "4" to 130_000,
                ),
            ),
        ),
        spec(
            VisualKind.BAR_LINE,
            "INR",
            Series("Spent", Series.ROLE_BAR, points = pts("W1" to 300_000, "W2" to 520_000, "W3" to 280_000)),
            Series("Limit", Series.ROLE_LINE, points = pts("W1" to 400_000, "W2" to 400_000, "W3" to 400_000)),
        ),
        spec(VisualKind.DONUT, "INR", Series("Share", points = cats)),
        spec(VisualKind.PROGRESS, "PERCENT", Series("Used", points = pts("Alpha" to 12_000, "Bravo" to 8_600, "Charlie" to 3_200))),
        spec(VisualKind.CALENDAR, "INR", Series("Days", points = (1..30).map { Point("$it", (it * 37L % 11) * 10_000) })),
        spec(VisualKind.TABLE, "INR", Series("Rows", points = pts("Alpha" to 420_000, "Bravo" to 260_000))),
    )
    private val trace = Trace(
        listOf(
            TraceStep("Fetched August budgets", StepPlace.PHONE, "get_budget_status(period: Aug)", "8 categories"),
            TraceStep("Asked Penny cloud to explain it", StepPlace.CLOUD, "explain_result", "1 request"),
        ),
        2_100,
        sent = "Why is {top_category} at {top_pct}? ACCOUNT_1 paid most",
        kept = listOf("Your name", "Balances", "Account names & numbers"),
    )

    @Composable
    private fun Board() {
        val c = PennyTheme.colors
        Row(Modifier.fillMaxSize().background(c.bg).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.width(370.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { specs.take(5).forEach { VisualCard(it) } }
            Column(Modifier.width(370.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                specs.drop(5).forEach { VisualCard(it) }
                TracePanel(trace, expanded = true, onToggle = {})
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PennyMark(40.dp, still = true)
                    RouteChip("On this phone", cloud = false)
                    RouteChip("Penny cloud · 18 left", cloud = true)
                }
            }
        }
    }

    private fun shoot(name: String, theme: ThemeId) {
        rule.setContent { PennyTheme(theme) { Board() } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("visuals-midnight", ThemeId.MIDNIGHT)

    @Test fun daylight() = shoot("visuals-daylight", ThemeId.DAYLIGHT)

    @Test fun parchment() = shoot("visuals-parchment", ThemeId.PARCHMENT)

    @Test fun royal() = shoot("visuals-royal", ThemeId.ROYAL)

    @Test fun lilac() = shoot("visuals-lilac", ThemeId.LILAC)
}
