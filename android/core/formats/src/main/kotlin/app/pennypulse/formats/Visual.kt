package app.pennypulse.formats

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Visual spec format (LLD 11 §3): v1, and v2 which adds the LINE variant "forecast" (LLD 23 §6.4, docs/formats/visual-forecast.md). */
@Serializable(with = VisualKindSerializer::class)
enum class VisualKind { STAT, HBAR, VBAR, LINE, BAR_LINE, DONUT, PROGRESS, CALENDAR, TABLE }

/** An unknown kind (written by a newer app) decodes to TABLE, the fallback every reader can draw. */
object VisualKindSerializer : KSerializer<VisualKind> {
    override val descriptor = PrimitiveSerialDescriptor("VisualKind", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): VisualKind {
        val name = decoder.decodeString()
        return VisualKind.entries.firstOrNull { it.name == name } ?: VisualKind.TABLE
    }

    override fun serialize(encoder: Encoder, value: VisualKind) = encoder.encodeString(value.name)
}

/** Money and counts are Long (minor units for INR), never floating point. */
@Serializable
data class Point(val x: String, val y: Long, val sensitivity: String = "NORMAL")

/** [unit] on a series overrides the spec's; BAR_LINE needs both series in the same unit. */
@Serializable
data class Series(val name: String, val role: String = ROLE_PRIMARY, val unit: String? = null, val points: List<Point>) {
    companion object {
        const val ROLE_PRIMARY = "PRIMARY"
        const val ROLE_BAR = "BAR"
        const val ROLE_LINE = "LINE"
        const val ROLE_DELTA = "DELTA"

        // v2, LINE variant "forecast". PRIMARY is the actual running total.
        const val ROLE_FORECAST = "FORECAST"
        const val ROLE_WHAT_IF = "WHAT_IF"
        const val ROLE_LIMIT = "LIMIT"
        const val ROLE_RANGE_LOW = "RANGE_LOW"
        const val ROLE_RANGE_HIGH = "RANGE_HIGH"
    }
}

/** v2: a captioned point on the axis (a payment's due date); [index] is null for one beyond the drawn axis. */
@Serializable
data class VisualMark(val label: String, val index: Int? = null)

/** v2: a figure with its word under it ("₹175", "so far"). */
@Serializable
data class VisualStat(val label: String, val value: Long)

@Serializable
data class VisualSpec(
    val v: Int = 1,
    val kind: VisualKind,
    val title: String,
    val unit: String,
    val series: List<Series>,
    val xAxis: String = "CATEGORY",
    val link: String? = null,
    val alt: String,
    /** v2: [VARIANT_FORECAST] on a LINE; null for every v1 chart. */
    val variant: String? = null,
    /** v2 forecast: the axis position of today, the last actual point, and the word to show there. */
    val todayIndex: Int? = null,
    val todayLabel: String? = null,
    val marks: List<VisualMark> = emptyList(),
    /** v2: a line under the chart ("Not enough logged days to project the rest"); the habit calendar's legend. */
    val note: String? = null,
    /** v2 cards: a line under the title, a status word beside it, and sentences under the drawing. */
    val subtitle: String? = null,
    val badge: String? = null,
    val lines: List<String> = emptyList(),
    /** v2 habit card: the figures above the calendar, the weekday headings (Monday first) and the empty cells before day one. */
    val stats: List<VisualStat> = emptyList(),
    val columns: List<String> = emptyList(),
    val leadingBlanks: Int = 0,
    /** v2 split bar: the part drawn in grey ("Everything else"). */
    val greyIndex: Int? = null,
) {
    /**
     * LLD 11 §3 limits. "Other" counts inside the total: HBAR 7 bars + Other = 8, DONUT 6 slices + Other = 7.
     * The builder that folds the rest into "Other" is later work; this only enforces the cap.
     */
    fun validate(): List<Problem> {
        val problems = mutableListOf<Problem>()

        fun bad(path: String, code: String) = problems.add(Problem(path, code))
        validateHeader(::bad)
        if (series.isEmpty()) {
            bad("series", "empty")
            return problems
        }
        if (variant != null) validateVariant(::bad)
        val first = series.first().points.size
        when (kind) {
            VisualKind.STAT -> {
                if (series.size > 2) bad("series", "stat_max_2")
                series.forEachIndexed { i, s -> if (s.points.size != 1) bad("series[$i].points", "stat_needs_1_value") }
            }
            VisualKind.HBAR -> capSingle(HBAR_MAX, "hbar_max_8", first, ::bad)
            VisualKind.VBAR -> capSingle(VBAR_MAX, "vbar_max_12", first, ::bad)
            VisualKind.DONUT -> capSingle(DONUT_MAX, "donut_max_7", first, ::bad)
            VisualKind.PROGRESS -> capSingle(PROGRESS_MAX, "progress_max_8", first, ::bad)
            VisualKind.TABLE -> capSingle(TABLE_MAX, "table_max_20", first, ::bad)
            VisualKind.CALENDAR -> if (series.size != 1) bad("series", "calendar_needs_1_period")
            VisualKind.LINE -> if (variant == VARIANT_FORECAST) {
                validateForecast(::bad)
            } else {
                if (series.size > LINE_MAX_SERIES) bad("series", "line_max_3_series")
                series.forEachIndexed { i, s -> if (s.points.size > LINE_MAX_POINTS) bad("series[$i].points", "line_max_60_points") }
            }
            VisualKind.BAR_LINE -> {
                val roles = series.map { it.role }.sorted()
                if (series.size != 2 || roles != listOf(Series.ROLE_BAR, Series.ROLE_LINE)) bad("series", "bar_line_needs_1_bar_1_line")
                if (series.map { it.unit ?: unit }.toSet().size > 1) bad("series", "bar_line_same_unit")
            }
        }
        return problems
    }

    private fun validateHeader(bad: (String, String) -> Unit) {
        if (v < 1) bad("v", "version_below_1")
        if (title.isBlank()) bad("title", "empty")
        if (alt.isBlank()) bad("alt", "empty")
    }

    /** Each v2 variant belongs to one kind and needs `v` 2; a phone that doesn't know it draws the plain kind. */
    private fun validateVariant(bad: (String, String) -> Unit) {
        val expected = VARIANTS[variant] ?: return bad("variant", "unknown_variant")
        if (expected != kind) bad("variant", "variant_wrong_kind")
        if (v < FORECAST_VERSION) bad("v", "variant_needs_v2")
        if (variant == VARIANT_HABIT) {
            if (columns.size != WEEK) bad("columns", "habit_needs_7_columns")
            if (leadingBlanks !in 0 until WEEK) bad("leadingBlanks", "habit_blanks_within_a_week")
            if (todayIndex == null || todayIndex !in series.first().points.indices) bad("todayIndex", "habit_today_on_calendar")
        }
        if (variant == VARIANT_SPLIT && greyIndex != null && greyIndex !in series.first().points.indices) bad("greyIndex", "split_grey_off_bar")
    }

    /**
     * The forecast chart. The axis is the actual points followed by the forecast points after today: the forecast, what-if and
     * range lines all start at today and run to the same end. A limit is one point, a horizontal line; the second is a reserve.
     */
    private fun validateForecast(bad: (String, String) -> Unit) {
        val byRole = series.groupBy { it.role }
        fun one(role: String) = byRole[role]?.singleOrNull()
        val known = setOf(
            Series.ROLE_PRIMARY,
            Series.ROLE_FORECAST,
            Series.ROLE_WHAT_IF,
            Series.ROLE_LIMIT,
            Series.ROLE_RANGE_LOW,
            Series.ROLE_RANGE_HIGH,
        )
        if (byRole.keys.any { it !in known }) bad("series", "forecast_unknown_role")
        if (byRole.any { (role, list) -> list.size > if (role == Series.ROLE_LIMIT) FORECAST_MAX_LIMITS else 1 }) bad("series", "forecast_repeated_role")
        if (series.any { (it.unit ?: unit) != unit }) bad("series", "forecast_same_unit")
        if (series.any { it.points.isEmpty() }) bad("series", "forecast_empty_series")
        val actual = one(Series.ROLE_PRIMARY)?.points
        if (actual.isNullOrEmpty()) {
            bad("series", "forecast_needs_actual")
            return
        }
        if (todayIndex != actual.lastIndex) bad("todayIndex", "forecast_today_is_last_actual")
        val ahead = one(Series.ROLE_FORECAST)?.points
        if (ahead != null && ahead.first().x != actual.last().x) bad("series", "forecast_starts_today")
        for (role in listOf(Series.ROLE_WHAT_IF, Series.ROLE_RANGE_LOW, Series.ROLE_RANGE_HIGH)) {
            val line = one(role)?.points ?: continue
            if (ahead == null || line.size != ahead.size) bad("series", "forecast_lines_same_length")
        }
        if ((one(Series.ROLE_RANGE_LOW) == null) != (one(Series.ROLE_RANGE_HIGH) == null)) bad("series", "forecast_range_needs_both")
        if (byRole[Series.ROLE_LIMIT].orEmpty().any { it.points.size != 1 }) bad("series", "forecast_limit_is_one_value")
        val axis = actual.size + maxOf((ahead?.size ?: 1) - 1, 0)
        if (axis > LINE_MAX_POINTS) bad("series", "line_max_60_points")
        if (marks.any { it.index != null && it.index !in 0 until axis }) bad("marks", "mark_off_axis")
    }

    private fun capSingle(max: Int, code: String, count: Int, bad: (String, String) -> Unit) {
        if (series.size != 1) bad("series", "needs_1_series")
        if (count > max) bad("series[0].points", code)
    }

    companion object {
        const val HBAR_MAX = 8
        const val VBAR_MAX = 12
        const val DONUT_MAX = 7
        const val PROGRESS_MAX = 8
        const val TABLE_MAX = 20
        const val LINE_MAX_SERIES = 3
        const val LINE_MAX_POINTS = 60
        const val VARIANT_FORECAST = "forecast"
        const val VARIANT_SPLIT = "split"
        const val VARIANT_HABIT = "habit"
        const val VARIANT_CHANGES = "changes"
        private const val WEEK = 7
        private val VARIANTS = mapOf(
            VARIANT_FORECAST to VisualKind.LINE,
            VARIANT_SPLIT to VisualKind.HBAR,
            VARIANT_HABIT to VisualKind.CALENDAR,
            VARIANT_CHANGES to VisualKind.TABLE,
        )
        const val FORECAST_VERSION = 2
        const val FORECAST_MAX_LIMITS = 2
    }
}

/** Reads and writes one visual spec v1 with [FormatJson]. A spec that cannot be read is null, never a crash (FC-73). */
object VisualCodec {
    fun decode(json: String): VisualSpec? = runCatching { FormatJson.decodeFromString(VisualSpec.serializer(), json) }.getOrNull()

    fun encode(spec: VisualSpec): String = FormatJson.encodeToString(VisualSpec.serializer(), spec)
}
