package app.pennypulse.formats

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Visual spec format v1 (LLD 11 §3). Types and limits only; nothing draws it yet. */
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
    }
}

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
) {
    /**
     * LLD 11 §3 limits. "Other" counts inside the total: HBAR 7 bars + Other = 8, DONUT 6 slices + Other = 7.
     * The builder that folds the rest into "Other" is later work; this only enforces the cap.
     */
    fun validate(): List<Problem> {
        val problems = mutableListOf<Problem>()

        fun bad(path: String, code: String) = problems.add(Problem(path, code))
        if (v < 1) bad("v", "version_below_1")
        if (title.isBlank()) bad("title", "empty")
        if (alt.isBlank()) bad("alt", "empty")
        if (series.isEmpty()) {
            bad("series", "empty")
            return problems
        }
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
            VisualKind.LINE -> {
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
    }
}

/** Reads and writes one visual spec v1 with [FormatJson]. A spec that cannot be read is null, never a crash (FC-73). */
object VisualCodec {
    fun decode(json: String): VisualSpec? = runCatching { FormatJson.decodeFromString(VisualSpec.serializer(), json) }.getOrNull()

    fun encode(spec: VisualSpec): String = FormatJson.encodeToString(VisualSpec.serializer(), spec)
}
