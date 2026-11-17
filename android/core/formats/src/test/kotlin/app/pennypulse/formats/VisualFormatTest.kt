package app.pennypulse.formats

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Visual spec format v1, limits from LLD 11 §3 with "Other" counted inside the total (P9 A5). */
class VisualFormatTest {
    private fun load(name: String) =
        FormatJson.decodeFromString(VisualSpec.serializer(), checkNotNull(javaClass.classLoader.getResource("visuals/$name.json")).readText())

    private fun points(n: Int) = List(n) { Point("c$it", it * 100L) }

    private fun spec(kind: VisualKind, vararg series: Series, unit: String = "INR") =
        VisualSpec(kind = kind, title = "t", unit = unit, series = series.toList(), alt = "a")

    private fun one(kind: VisualKind, n: Int) = spec(kind, Series("s", points = points(n))).validate()

    @Test fun everyKindHasASampleThatValidates() {
        for (kind in VisualKind.entries) {
            val sample = load(kind.name.lowercase())
            assertEquals(kind, sample.kind)
            assertEquals(emptyList(), sample.validate(), kind.name)
        }
    }

    @Test fun unknownKindFallsBackToTable() {
        assertEquals(VisualKind.TABLE, load("unknown_kind").kind)
    }

    @Test fun hbarAllowsEightAndRejectsNine() {
        assertTrue(one(VisualKind.HBAR, 8).isEmpty())
        assertEquals(listOf(Problem("series[0].points", "hbar_max_8")), one(VisualKind.HBAR, 9))
    }

    @Test fun vbarAllowsTwelveAndRejectsThirteen() {
        assertTrue(one(VisualKind.VBAR, 12).isEmpty())
        assertEquals("vbar_max_12", one(VisualKind.VBAR, 13).single().code)
    }

    @Test fun donutAllowsSixSlicesPlusOtherAndRejectsEight() {
        assertTrue(one(VisualKind.DONUT, 7).isEmpty())
        assertEquals("donut_max_7", one(VisualKind.DONUT, 8).single().code)
    }

    @Test fun progressAllowsEightAndRejectsNine() {
        assertTrue(one(VisualKind.PROGRESS, 8).isEmpty())
        assertEquals("progress_max_8", one(VisualKind.PROGRESS, 9).single().code)
    }

    @Test fun tableAllowsTwentyAndRejectsTwentyOne() {
        assertTrue(one(VisualKind.TABLE, 20).isEmpty())
        assertEquals("table_max_20", one(VisualKind.TABLE, 21).single().code)
    }

    @Test fun lineAllowsThreeLinesOfSixtyPointsOnly() {
        val s = { Series("s", points = points(60)) }
        assertTrue(spec(VisualKind.LINE, s(), s(), s()).validate().isEmpty())
        assertEquals("line_max_3_series", spec(VisualKind.LINE, s(), s(), s(), s()).validate().single().code)
        assertEquals("line_max_60_points", spec(VisualKind.LINE, Series("s", points = points(61))).validate().single().code)
    }

    @Test fun statNeedsOneValueAndAtMostOneDelta() {
        assertTrue(spec(VisualKind.STAT, Series("s", points = points(1))).validate().isNotEmpty().not())
        assertEquals("stat_needs_1_value", spec(VisualKind.STAT, Series("s", points = points(2))).validate().single().code)
    }

    @Test fun calendarNeedsExactlyOnePeriod() {
        val s = Series("s", points = points(30))
        assertEquals("calendar_needs_1_period", spec(VisualKind.CALENDAR, s, s).validate().single().code)
    }

    @Test fun barLineNeedsOneBarOneLineInTheSameUnit() {
        val bar = Series("b", Series.ROLE_BAR, points = points(3))
        val line = Series("l", Series.ROLE_LINE, points = points(3))
        assertTrue(spec(VisualKind.BAR_LINE, bar, line).validate().isEmpty())
        assertEquals("bar_line_needs_1_bar_1_line", spec(VisualKind.BAR_LINE, bar, bar).validate().single().code)
        val count = line.copy(unit = "COUNT")
        assertEquals("bar_line_same_unit", spec(VisualKind.BAR_LINE, bar, count).validate().single().code)
    }

    @Test fun missingAltTitleOrSeriesIsReported() {
        val bad = VisualSpec(v = 0, kind = VisualKind.TABLE, title = "", unit = "INR", series = emptyList(), alt = "")
        assertEquals(setOf("version_below_1", "empty"), bad.validate().map { it.code }.toSet())
        assertEquals(4, bad.validate().size)
    }
}
