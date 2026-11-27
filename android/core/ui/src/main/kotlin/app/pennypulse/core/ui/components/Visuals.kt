package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyColors
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.heading
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualSpec

/**
 * Draws one [VisualKind] (LLD 11 §3). Charts are data, not drawings: the numbers come from the spec, the colours from the theme, so
 * every chart follows all five themes. Adding a kind is a new renderer here plus its enum value (an app update, FC-73).
 */
interface VisualRenderer {
    val kind: VisualKind

    @Composable
    fun Render(spec: VisualSpec)
}

/** Every renderer by kind. A kind with no renderer draws as [TableRenderer], the fallback every reader has (FC-73). */
val VisualRenderers: Map<VisualKind, VisualRenderer> =
    listOf(StatRenderer, HBarRenderer, VBarRenderer, LineRenderer, BarLineRenderer, DonutRenderer, ProgressRenderer, CalendarRenderer, TableRenderer)
        .associateBy { it.kind }

/** A chart in the chat thread: a card with the title, the drawing and the spec's [VisualSpec.alt] for TalkBack (FC-75). */
@Composable
fun VisualCard(
    spec: VisualSpec,
    modifier: Modifier = Modifier,
    renderers: Map<VisualKind, VisualRenderer> = VisualRenderers,
) {
    PennyCard(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spec.alt }) {
        Column(Modifier.padding(PennyTheme.spacing.s14), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
            CardHeading(spec)
            (renderers[spec.kind] ?: TableRenderer).Render(spec)
            // The change list sets its own lines out under a divider.
            if (spec.variant != VisualSpec.VARIANT_CHANGES) {
                spec.lines.forEach { BasicText(it, style = PennyTheme.type.s115.colored(PennyTheme.colors.muted)) }
            }
        }
    }
}

/** The title, with the status word beside it and the summary under it when the card has them. */
@Composable
private fun CardHeading(spec: VisualSpec) {
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            BasicText(spec.title, style = PennyTheme.type.s135.medium().heading(PennyTheme.type.headingFamily), modifier = Modifier.weight(1f))
            spec.badge?.let { StatusPill(it, StatusTone.Bad) }
        }
        spec.subtitle?.let { BasicText(it, style = PennyTheme.type.s105.colored(PennyTheme.colors.muted)) }
    }
}

/**
 * A value in the spec's unit: INR is minor units, PERCENT is hundredths of a percent (10000 = 100%, like Analysis), anything else
 * is a plain count. [short] is for axis and cell labels.
 */
internal fun formatValue(
    y: Long,
    unit: String,
    short: Boolean = false,
): String = when (unit) {
    "INR" -> if (short) "₹" + abbreviate(y) else MoneyFormatter.formatRounded(Money(y))
    "PERCENT" -> "${y / HUNDREDTHS}%"
    else -> y.toString()
}

private const val HUNDREDTHS = 100
private const val RUPEE = 100L
private const val THOUSAND = 1_000L
private const val LAKH = 100_000L
private const val CRORE = 10_000_000L

/** `950`, `12.4k`, `1.2L`, `3.4Cr`, truncated (never rounded up into the next unit). */
private fun abbreviate(minor: Long): String {
    val rupees = kotlin.math.abs(minor) / RUPEE
    val sign = if (minor < 0) "-" else ""
    fun tenths(unit: Long): String {
        val t = rupees * 10 / unit
        return if (t % 10 == 0L) (t / 10).toString() else "${t / 10}.${t % 10}"
    }
    return sign + when {
        rupees < THOUSAND -> rupees.toString()
        rupees < LAKH -> tenths(THOUSAND) + "k"
        rupees < CRORE -> tenths(LAKH) + "L"
        else -> tenths(CRORE) + "Cr"
    }
}

private fun Series.unitOr(spec: VisualSpec) = unit ?: spec.unit

/** The categorical palette (d1..d8), so neighbouring bars and slices never blend; the last colour is "Other". */
internal fun PennyColors.series(i: Int, other: Boolean = false): Color = if (other) donut.last() else donut[i % (donut.size - 1)]

private fun isOther(label: String) = label.equals("Other", ignoreCase = true) || label.startsWith("Other (")

@Composable
private fun Legend(
    color: Color,
    label: String,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5)) {
        Box(Modifier.size(8.dp).background(color, RoundedCornerShape(PennyTheme.radii.r4 / 2)))
        BasicText(label, style = PennyTheme.type.s105.colored(PennyTheme.colors.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One big number with an optional comparison (the DELTA series). */
object StatRenderer : VisualRenderer {
    override val kind = VisualKind.STAT

    @Composable
    override fun Render(spec: VisualSpec) {
        val c = PennyTheme.colors
        val main = spec.series.firstOrNull { it.role != Series.ROLE_DELTA } ?: spec.series.first()
        val delta = spec.series.firstOrNull { it.role == Series.ROLE_DELTA }
        Column {
            BasicText(formatValue(main.points.first().y, main.unitOr(spec)), style = PennyTheme.type.s34.medium())
            delta?.points?.firstOrNull()?.let { p ->
                val sign = if (p.y >= 0) "+" else "−"
                BasicText(
                    "$sign${formatValue(kotlin.math.abs(p.y), delta.unitOr(spec))} · ${delta.name}",
                    style = PennyTheme.type.s115.colored(c.muted),
                    modifier = Modifier.padding(top = PennyTheme.spacing.s4),
                )
            }
        }
    }
}

/** Categories compared side by side: one row each, the bar in its own palette colour, the value at the end. */
object HBarRenderer : VisualRenderer {
    override val kind = VisualKind.HBAR

    @Composable
    override fun Render(spec: VisualSpec) {
        if (spec.variant == VisualSpec.VARIANT_SPLIT) {
            SplitBar(spec)
            return
        }
        val c = PennyTheme.colors
        val s = spec.series.first()
        val max = s.points.maxOfOrNull { it.y }?.coerceAtLeast(1L) ?: 1L
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            s.points.forEachIndexed { i, p ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(p.x, style = PennyTheme.type.s115, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(formatValue(p.y, s.unitOr(spec)), style = PennyTheme.type.s115.colored(c.muted))
                    }
                    Bar(p.y.toFloat() / max, c.series(i, isOther(p.x)), Modifier.padding(top = PennyTheme.spacing.s4))
                }
            }
        }
    }
}

@Composable
private fun Bar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val track = PennyTheme.colors.track
    Canvas(modifier.fillMaxWidth().height(7.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = size.width * fraction.coerceIn(0f, 1f)
        if (w > 0f) drawRoundRect(color, size = Size(w.coerceAtLeast(size.height), size.height), cornerRadius = r)
    }
}

/** Bars over time (months, weeks): one series, labels under the bars, the value of the tallest on top. */
object VBarRenderer : VisualRenderer {
    override val kind = VisualKind.VBAR

    @Composable
    override fun Render(spec: VisualSpec) {
        val s = spec.series.first()
        Columns(s.points.map { it.y }, s.points.map { it.x }, s.unitOr(spec), PennyTheme.colors.series(0), line = null)
    }
}

/** Spend bars with a limit line; every series keeps its own unit and validation refuses mixed units (PP-D76). */
object BarLineRenderer : VisualRenderer {
    override val kind = VisualKind.BAR_LINE

    @Composable
    override fun Render(spec: VisualSpec) {
        val c = PennyTheme.colors
        val bars = spec.series.firstOrNull { it.role == Series.ROLE_BAR } ?: spec.series.first()
        val line = spec.series.firstOrNull { it.role == Series.ROLE_LINE }
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s8)) {
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14)) {
                Legend(c.series(0), bars.name)
                line?.let { Legend(c.neg, it.name) }
            }
            Columns(bars.points.map { it.y }, bars.points.map { it.x }, bars.unitOr(spec), c.series(0), line?.points?.map { it.y })
        }
    }
}

@Composable
private fun Columns(
    values: List<Long>,
    labels: List<String>,
    unit: String,
    color: Color,
    line: List<Long>?,
) {
    val c = PennyTheme.colors
    val max = (values + line.orEmpty()).maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Column {
        BasicText(formatValue(max, unit, short = true), style = PennyTheme.type.s95.colored(c.mutedDim))
        Canvas(Modifier.fillMaxWidth().height(120.dp).padding(top = PennyTheme.spacing.s4)) {
            val slot = size.width / values.size.coerceAtLeast(1)
            val barW = slot * BAR_SHARE
            drawLine(c.grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            values.forEachIndexed { i, v ->
                val h = size.height * v / max
                val over = line != null && i < line.size && v > line[i]
                drawRoundRect(
                    if (over) c.bad else color,
                    topLeft = Offset(i * slot + (slot - barW) / 2, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            }
            if (line != null && line.isNotEmpty()) {
                val path = Path()
                line.forEachIndexed { i, v ->
                    val x = i * slot + slot / 2
                    val y = size.height - size.height * v / max
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, c.neg, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s4)) {
            labels.forEach {
                BasicText(
                    it,
                    style = PennyTheme.type.s95.colored(c.mutedDim).copy(textAlign = TextAlign.Center),
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

private const val BAR_SHARE = 0.6f

/** A trend: up to three lines, each in its palette colour, with first and last labels under the chart. The forecast variant has its own. */
object LineRenderer : VisualRenderer {
    override val kind = VisualKind.LINE

    @Composable
    override fun Render(spec: VisualSpec) {
        if (spec.variant == VisualSpec.VARIANT_FORECAST && spec.series.any { it.role == Series.ROLE_PRIMARY }) {
            ForecastChart(spec)
            return
        }
        val c = PennyTheme.colors
        val all = spec.series.flatMap { s -> s.points.map { it.y } }
        val max = all.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val min = (all.minOrNull() ?: 0L).coerceAtMost(0L)
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
            if (spec.series.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14)) { spec.series.forEachIndexed { i, s -> Legend(c.series(i), s.name) } }
            }
            BasicText(formatValue(max, spec.series.first().unitOr(spec), short = true), style = PennyTheme.type.s95.colored(c.mutedDim))
            Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                drawLine(c.grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                spec.series.forEachIndexed { si, s ->
                    if (s.points.isEmpty()) return@forEachIndexed
                    val step = if (s.points.size > 1) size.width / (s.points.size - 1) else 0f
                    val path = Path()
                    s.points.forEachIndexed { i, p ->
                        val x = i * step
                        val y = size.height - size.height * (p.y - min) / (max - min).coerceAtLeast(1L)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, c.series(si), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            val pts = spec.series.first().points
            if (pts.isNotEmpty()) {
                Row(Modifier.fillMaxWidth()) {
                    BasicText(pts.first().x, style = PennyTheme.type.s95.colored(c.mutedDim), modifier = Modifier.weight(1f))
                    BasicText(pts.last().x, style = PennyTheme.type.s95.colored(c.mutedDim))
                }
            }
        }
    }
}

/** Share of the total: the ring in the categorical palette ("Other" grey), the legend beside it. */
object DonutRenderer : VisualRenderer {
    override val kind = VisualKind.DONUT

    @Composable
    override fun Render(spec: VisualSpec) {
        val c = PennyTheme.colors
        val s = spec.series.first()
        val total = s.points.sumOf { it.y.coerceAtLeast(0L) }.coerceAtLeast(1L)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s14)) {
            Canvas(Modifier.width(110.dp).aspectRatio(1f)) {
                val stroke = size.minDimension * RING
                var start = -90f
                s.points.forEachIndexed { i, p ->
                    val sweep = 360f * p.y.coerceAtLeast(0L) / total
                    drawArc(
                        c.series(i, isOther(p.x)),
                        start,
                        sweep - GAP.coerceAtMost(sweep),
                        useCenter = false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(stroke),
                    )
                    start += sweep
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s5)) {
                s.points.forEachIndexed { i, p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Legend(c.series(i, isOther(p.x)), p.x) }
                        BasicText("${p.y * PERCENT / total}%", style = PennyTheme.type.s105.colored(c.muted))
                    }
                }
            }
        }
    }

    private const val RING = 0.24f
    private const val GAP = 1.2f
    private const val PERCENT = 100
}

/** Budget-style bars: each row's share used, the Budget page's green-to-red ramp, the figure in its tone (Analysis "Budget used"). */
object ProgressRenderer : VisualRenderer {
    override val kind = VisualKind.PROGRESS

    @Composable
    override fun Render(spec: VisualSpec) {
        val c = PennyTheme.colors
        val s = spec.series.first()
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
            s.points.forEach { p ->
                val tenths = (p.y / TENTHS).toInt()
                val tone = when {
                    tenths >= FULL -> c.bad
                    tenths >= NEAR -> c.warn
                    else -> c.ok
                }
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(p.x, style = PennyTheme.type.s12, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(formatValue(p.y, s.unitOr(spec)), style = PennyTheme.type.s12.medium().colored(tone))
                    }
                    PaceProgressBar(tenths.coerceAtMost(FULL), Modifier.padding(top = PennyTheme.spacing.s5), fill = BarFill.Ramp, height = 6.dp)
                }
            }
        }
    }

    private const val TENTHS = 10L
    private const val FULL = 1000
    private const val NEAR = 800
}

/** A daily heatmap over one period: seven columns, each day tinted by its share of the busiest day (the theme's heat ramp). */
object CalendarRenderer : VisualRenderer {
    override val kind = VisualKind.CALENDAR

    @Composable
    override fun Render(spec: VisualSpec) {
        if (spec.variant == VisualSpec.VARIANT_HABIT) {
            HabitCalendar(spec)
            return
        }
        val c = PennyTheme.colors
        val s = spec.series.first()
        val max = s.points.maxOfOrNull { it.y }?.coerceAtLeast(1L) ?: 1L
        Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
            s.points.chunked(WEEK).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
                    week.forEach { p ->
                        val step = if (p.y <= 0) 0 else ((p.y * c.heat.size + max - 1) / max).toInt().coerceIn(1, c.heat.size)
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).background(
                                if (step == 0) c.track else c.heat[step - 1],
                                RoundedCornerShape(PennyTheme.radii.r4),
                            ),
                        )
                    }
                    repeat(WEEK - week.size) { Box(Modifier.weight(1f)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6), verticalAlignment = Alignment.CenterVertically) {
                BasicText(formatValue(0, s.unitOr(spec), short = true), style = PennyTheme.type.s95.colored(c.mutedDim))
                c.heat.forEach { Box(Modifier.size(10.dp).background(it, CircleShape)) }
                BasicText(formatValue(max, s.unitOr(spec), short = true), style = PennyTheme.type.s95.colored(c.mutedDim))
            }
        }
    }

    private const val WEEK = 7
}

/** Exact figures, and the fallback for any kind this app does not know (FC-73). */
object TableRenderer : VisualRenderer {
    override val kind = VisualKind.TABLE

    @Composable
    override fun Render(spec: VisualSpec) {
        if (spec.variant == VisualSpec.VARIANT_CHANGES) {
            ChangeList(spec)
            return
        }
        val c = PennyTheme.colors
        Column {
            spec.series.forEach { s ->
                if (spec.series.size >
                    1
                ) {
                    BasicText(s.name, style = PennyTheme.type.s105.medium().colored(c.muted), modifier = Modifier.padding(top = PennyTheme.spacing.s6))
                }
                s.points.forEachIndexed { i, p ->
                    if (i > 0) RowDivider()
                    Row(Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s7)) {
                        BasicText(p.x, style = PennyTheme.type.s12, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BasicText(formatValue(p.y, s.unitOr(spec)), style = PennyTheme.type.s12)
                    }
                }
            }
        }
    }
}
