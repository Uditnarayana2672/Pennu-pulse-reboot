package app.pennypulse.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.VisualCard
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualMark
import app.pennypulse.formats.VisualSpec
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The forecast chart (P17 part E, LLD 23 §6.4) in all five themes: over the plan with a what-if, under it by very little (the
 * end labels must not overlap), and too little logged to project. Invented test values.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h1000dp-xhdpi")
class ForecastChartScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun days(from: Int, values: List<Long>) = values.mapIndexed { i, y -> Point("${from + i} Jun", y * 100) }

    private val actual: List<Long> = (1..22).map { if (it < 12) 900L * it else 9_900L + 700L * (it - 11) }
    private val ahead: List<Long> = (0..8).map { actual.last() + 1_150L * it + if (it >= 5) 1_300 else 0 }

    private fun forecast(plan: Long, whatIf: Boolean) = VisualSpec(
        v = 2,
        kind = VisualKind.LINE,
        variant = VisualSpec.VARIANT_FORECAST,
        title = "Where this period is heading",
        unit = "INR",
        series = listOfNotNull(
            Series("Spent", points = days(1, actual)),
            Series("usual", Series.ROLE_FORECAST, points = days(22, ahead)),
            Series("what-if", Series.ROLE_WHAT_IF, points = days(22, ahead.mapIndexed { i, y -> y + 550L * i })).takeIf { whatIf },
            Series("range", Series.ROLE_RANGE_LOW, points = days(22, ahead.mapIndexed { i, y -> y - 220L * i })),
            Series("range", Series.ROLE_RANGE_HIGH, points = days(22, ahead.mapIndexed { i, y -> y + 260L * i })),
            Series("Plan", Series.ROLE_LIMIT, points = listOf(Point("30 Jun", plan * 100))),
        ),
        todayIndex = 21,
        todayLabel = "today",
        marks = listOf(VisualMark("Water ₹1,300 due 27 Jun", 26)),
        alt = "a",
    )

    private val thin = VisualSpec(
        v = 2,
        kind = VisualKind.LINE,
        variant = VisualSpec.VARIANT_FORECAST,
        title = "Where this period is heading",
        unit = "INR",
        series = listOf(
            Series("Spent", points = days(1, listOf(0, 400, 400, 400, 700))),
            Series("Plan", Series.ROLE_LIMIT, points = listOf(Point("30 Jun", 200_000))),
        ),
        todayIndex = 4,
        todayLabel = "today",
        marks = listOf(VisualMark("Water ₹1,300 due 27 Jun")),
        note = "Not enough logged days to project the rest",
        alt = "a",
    )

    private fun shoot(name: String, theme: ThemeId) {
        val specs = listOf(forecast(plan = 25_000, whatIf = true), forecast(plan = ahead.last() + 400, whatIf = false), thin)
        specs.forEach { assert(it.validate().isEmpty()) { it.validate() } }
        rule.setContent {
            PennyTheme(theme) {
                Column(
                    Modifier.fillMaxSize().background(PennyTheme.colors.bg).padding(14.dp).width(362.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    specs.forEach { VisualCard(it) }
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("forecast-midnight", ThemeId.MIDNIGHT)

    @Test fun daylight() = shoot("forecast-daylight", ThemeId.DAYLIGHT)

    @Test fun parchment() = shoot("forecast-parchment", ThemeId.PARCHMENT)

    @Test fun royal() = shoot("forecast-royal", ThemeId.ROYAL)

    @Test fun lilac() = shoot("forecast-lilac", ThemeId.LILAC)
}
