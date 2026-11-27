package app.pennypulse.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import app.pennypulse.formats.VisualSpec
import app.pennypulse.formats.VisualStat
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The month-end cards (P17 part E2) in all five themes, with the figures of the approved comp
 * (design/forecast-cards/comp.html): split bar, two category cards, the habit calendar and the changes list.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h1100dp-xhdpi")
class MonthEndCardsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun spec(kind: VisualKind, variant: String, title: String, vararg series: Series) =
        VisualSpec(v = 2, kind = kind, variant = variant, title = title, unit = "INR", series = series.toList(), alt = "a")

    private fun running(vararg rupees: Long) = rupees.mapIndexed { i, r -> Point("${i + 1}", r * 100) }

    private fun category(name: String, badge: String, subtitle: String, actual: List<Point>, ahead: List<Long>, limit: Long, lines: List<String>) = spec(
        VisualKind.LINE,
        VisualSpec.VARIANT_FORECAST,
        name,
        Series(name, points = actual),
        Series("expected", Series.ROLE_FORECAST, points = ahead.mapIndexed { i, r -> Point(if (i == 0) actual.last().x else "${actual.size + i}", r * 100) }),
        Series("limit", Series.ROLE_LIMIT, points = listOf(Point("end", limit * 100))),
    ).copy(todayIndex = actual.lastIndex, badge = badge, subtitle = subtitle, lines = lines)

    private val specs = listOf(
        spec(
            VisualKind.HBAR,
            VisualSpec.VARIANT_SPLIT,
            "Where the ₹4,200 comes from",
            Series(
                "s",
                points = listOf(Point("Food", 210_000), Point("Shopping", 130_000), Point("Habits elsewhere", 54_000), Point("Everything else", 26_000)),
            ),
        ).copy(greyIndex = 3),
        category(
            "Food",
            "Over pace",
            "₹7,100 spent · ₹2,100 over by 30 Nov",
            running(300, 700, 1_100, 1_500, 2_000, 2_700, 3_500, 4_400, 5_300, 6_200, 6_700, 7_100),
            listOf(7_100, 7_700, 8_300, 8_900, 9_500, 10_100),
            8_000,
            listOf("Highest: 18 Nov ₹1,100 · 17 Nov ₹950 · 14 Nov ₹900", "6 days above ₹267 a day"),
        ),
        category(
            "Shopping",
            "Over limit",
            "₹4,300 spent · ₹1,300 over by 30 Nov",
            running(0, 0, 0, 0, 0, 0, 0, 2_600, 2_600, 2_600, 4_300, 4_300),
            listOf(4_300, 4_300, 4_300, 4_300, 4_300, 4_300),
            3_000,
            listOf("From 2 purchases: 8 Nov ₹2,600 · 15 Nov ₹1,700"),
        ),
        spec(
            VisualKind.CALENDAR,
            VisualSpec.VARIANT_HABIT,
            "Your \"namma coffee\" payments",
            Series("s", points = (1..30).map { Point("$it", if (it in setOf(2, 4, 6, 10, 12)) 3_500 else 0) }),
        ).copy(
            subtitle = "Cafe · about ₹35 · 3:05 pm – 3:50 pm · weekdays",
            stats = listOf(VisualStat("so far", 17_500), VisualStat("still expected", 7_000), VisualStat("by 30 Nov", 24_500)),
            columns = listOf("M", "T", "W", "T", "F", "S", "S"),
            leadingBlanks = 6,
            todayIndex = 19,
            note = "● paid   ○ no payment logged   · still to come",
        ),
        spec(
            VisualKind.TABLE,
            VisualSpec.VARIANT_CHANGES,
            "What changes would do",
            Series(
                "save {value}",
                points = listOf(
                    Point("If Food stays at ₹267 a day", 90_000),
                    Point("If your \"bakery\" payments are half as often", 5_000),
                    Point("If your \"namma coffee\" payments are half as often", 3_500),
                ),
            ),
        ).copy(lines = listOf("All three: save ₹985", "₹3,215 over instead of ₹4,200")),
    )

    private fun shoot(name: String, theme: ThemeId) {
        specs.forEach { assert(it.validate().isEmpty()) { "${it.title}: ${it.validate()}" } }
        rule.setContent {
            PennyTheme(theme) {
                Column(Modifier.fillMaxSize().background(PennyTheme.colors.bg).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    specs.forEach { VisualCard(it) }
                }
            }
        }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("month-end-midnight", ThemeId.MIDNIGHT)

    @Test fun daylight() = shoot("month-end-daylight", ThemeId.DAYLIGHT)

    @Test fun parchment() = shoot("month-end-parchment", ThemeId.PARCHMENT)

    @Test fun royal() = shoot("month-end-royal", ThemeId.ROYAL)

    @Test fun lilac() = shoot("month-end-lilac", ThemeId.LILAC)
}
