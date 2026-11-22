package app.pennypulse.core.ai.workflow

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualCodec
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualSpec
import app.pennypulse.formats.VisualTemplate

/**
 * A chart from a workflow's step results (LLD 11 §3-§4, LLD 21 §11.3): the file names the kind, title, unit and which step series to
 * draw (`s1.categories`, or a plain name for the first step that has it); every number comes from the steps. The LLD 11 limits are
 * applied here: the rest of an HBAR or DONUT folds into "Other", long lists are cut. A chart that still fails validation, or has no
 * points, is left out rather than drawn wrong (FC-73).
 */
object Visuals {
    const val UNIT_MONEY = "INR"

    /** Hundredths of a percent (docs/formats/README.md). */
    const val UNIT_PERCENT = "PERCENT"
    private const val HUNDREDTHS = 100L
    private const val OTHER = "Other"
    private val SINGLE = setOf(VisualKind.VBAR, VisualKind.HBAR, VisualKind.DONUT, VisualKind.PROGRESS, VisualKind.TABLE)

    fun build(
        template: VisualTemplate,
        outputs: List<StepOutput>,
        title: String,
    ): String? {
        val found = template.seriesFrom.mapNotNull { ref -> find(ref, outputs)?.let { (name, points) -> Series(name, points = points) } }
        // Kinds that draw one series take the points of every named series in order (three months of savings, one bar each).
        val merged = if (template.kind in SINGLE && found.size > 1) listOf(Series(found.first().name, points = found.flatMap { it.points })) else found
        val series = merged.map { capped(template.kind, it) }.filter { it.points.isNotEmpty() }
        if (series.isEmpty()) return null
        val unit = template.unit ?: UNIT_MONEY
        val spec = VisualSpec(kind = template.kind, title = title, unit = unit, series = series, xAxis = xAxis(template.kind), alt = alt(title, series, unit))
        return if (spec.validate().isEmpty()) VisualCodec.encode(spec) else null
    }

    private fun find(
        ref: String,
        outputs: List<StepOutput>,
    ): Pair<String, List<Point>>? {
        val step = ref.substringBefore('.', "").removePrefix("s").toIntOrNull()
        val name = ref.substringAfter('.')
        if (step != null) return outputs.getOrNull(step - 1)?.series?.get(name)?.let { name to it }
        return outputs.firstNotNullOfOrNull { it.series[ref] }?.let { ref to it }
    }

    private fun capped(
        kind: VisualKind,
        s: Series,
    ): Series {
        val p = s.points
        val points = when (kind) {
            VisualKind.HBAR -> fold(p, VisualSpec.HBAR_MAX)
            VisualKind.DONUT -> fold(p.filter { it.y > 0 }, VisualSpec.DONUT_MAX)
            VisualKind.VBAR -> p.takeLast(VisualSpec.VBAR_MAX)
            VisualKind.PROGRESS -> p.take(VisualSpec.PROGRESS_MAX)
            VisualKind.TABLE -> p.take(VisualSpec.TABLE_MAX)
            VisualKind.LINE -> p.takeLast(VisualSpec.LINE_MAX_POINTS)
            VisualKind.STAT -> p.take(1)
            VisualKind.CALENDAR, VisualKind.BAR_LINE -> p
        }
        return s.copy(points = points)
    }

    /** Keeps the biggest [max] - 1 and sums the rest into "Other" (it counts inside the cap). */
    private fun fold(
        points: List<Point>,
        max: Int,
    ): List<Point> {
        if (points.size <= max) return points
        val sorted = points.sortedByDescending { it.y }
        val rest = sorted.drop(max - 1)
        val mark = if (rest.any { it.sensitivity != "NORMAL" }) rest.first { it.sensitivity != "NORMAL" }.sensitivity else "NORMAL"
        return sorted.take(max - 1) + Point(OTHER, rest.sumOf { it.y }, mark)
    }

    private fun xAxis(kind: VisualKind): String =
        when (kind) {
            VisualKind.LINE, VisualKind.CALENDAR -> "TIME"
            else -> "CATEGORY"
        }

    /** The same data in words, for screen readers (LLD 11 §3). */
    private fun alt(
        title: String,
        series: List<Series>,
        unit: String,
    ): String {
        val parts = series.flatMap { s -> s.points.map { "${it.x} ${shown(it.y, unit)}" } }
        return "$title: ${parts.joinToString(", ")}"
    }

    private fun shown(
        y: Long,
        unit: String,
    ): String =
        when (unit) {
            UNIT_MONEY -> MoneyFormatter.format(Money(y))
            UNIT_PERCENT -> "${y / HUNDREDTHS}%"
            else -> y.toString()
        }
}
