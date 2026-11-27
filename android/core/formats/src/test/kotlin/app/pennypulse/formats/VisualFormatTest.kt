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

    // v2: the forecast variant (docs/formats/visual-forecast.md)

    @Test fun theForecastSampleReadsValidatesAndRoundTrips() {
        val sample = load("line_forecast")
        assertEquals(VisualSpec.VARIANT_FORECAST, sample.variant)
        assertEquals(emptyList(), sample.validate())
        assertEquals(sample, VisualCodec.decode(VisualCodec.encode(sample)))
    }

    @Test fun aV1LineKeepsItsLimitsAndHasNoVariant() {
        val line = load("line")
        assertEquals(null, line.variant)
        assertTrue(line.marks.isEmpty())
    }

    @Test fun theForecastRulesAreChecked() {
        val sample = load("line_forecast")
        fun codes(spec: VisualSpec) = spec.validate().map { it.code }.toSet()
        fun without(role: String) = sample.copy(series = sample.series.filter { it.role != role })
        assertTrue("variant_needs_v2" in codes(sample.copy(v = 1)))
        assertTrue("forecast_needs_actual" in codes(without(Series.ROLE_PRIMARY)))
        assertTrue("forecast_today_is_last_actual" in codes(sample.copy(todayIndex = 1)))
        assertTrue("forecast_range_needs_both" in codes(without(Series.ROLE_RANGE_LOW)))
        assertTrue("forecast_lines_same_length" in codes(without(Series.ROLE_FORECAST)))
        assertTrue("forecast_unknown_role" in codes(sample.copy(series = sample.series + Series("x", Series.ROLE_BAR, points = points(1)))))
        assertTrue("forecast_repeated_role" in codes(sample.copy(series = sample.series + sample.series[1])))
        assertTrue("forecast_limit_is_one_value" in codes(sample.copy(series = sample.series.dropLast(1) + Series("p", Series.ROLE_LIMIT, points = points(2)))))
        assertTrue("mark_off_axis" in codes(sample.copy(marks = listOf(VisualMark("late", 9)))))
    }

    @Test fun aThinForecastIsTheActualLineAlone() {
        val sample = load("line_forecast")
        val thin = sample.copy(series = sample.series.filter { it.role == Series.ROLE_PRIMARY }, marks = listOf(VisualMark("bill")), note = "n")
        assertEquals(emptyList(), thin.validate())
    }

    @Test fun theCardVariantsBelongToTheirKindsAndAreChecked() {
        fun codes(spec: VisualSpec) = spec.validate().map { it.code }.toSet()
        val bar = spec(VisualKind.HBAR, Series("s", points = points(3))).copy(v = 2, variant = VisualSpec.VARIANT_SPLIT, greyIndex = 2)
        assertEquals(emptySet(), codes(bar))
        assertTrue("split_grey_off_bar" in codes(bar.copy(greyIndex = 3)))
        assertTrue("variant_wrong_kind" in codes(bar.copy(kind = VisualKind.TABLE)))
        assertTrue("variant_needs_v2" in codes(bar.copy(v = 1)))
        assertTrue("unknown_variant" in codes(bar.copy(variant = "pie")))
        val habit = spec(VisualKind.CALENDAR, Series("s", points = points(30)))
            .copy(v = 2, variant = VisualSpec.VARIANT_HABIT, columns = List(7) { "d" }, leadingBlanks = 6, todayIndex = 19)
        assertEquals(emptySet(), codes(habit))
        assertTrue("habit_needs_7_columns" in codes(habit.copy(columns = emptyList())))
        assertTrue("habit_blanks_within_a_week" in codes(habit.copy(leadingBlanks = 7)))
        assertTrue("habit_today_on_calendar" in codes(habit.copy(todayIndex = null)))
        assertEquals(habit, VisualCodec.decode(VisualCodec.encode(habit)))
    }
}
