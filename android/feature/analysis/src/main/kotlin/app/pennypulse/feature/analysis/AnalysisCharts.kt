package app.pennypulse.feature.analysis

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.domain.analysis.AnalysisMath
import app.pennypulse.domain.analysis.CalendarCell
import app.pennypulse.domain.analysis.DonutSlice
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val FULL_CIRCLE = 360f
private const val QUARTER = 90f
private const val GAP_DP = 1.5f
private const val PAD_HEAD = 12f

/** Donut diameter and hole, as in the comp: a 150px ring around a 76px hole. */
private val DonutSize = 150.dp
private val DonutHole = 76.dp

/**
 * The expense/income donut: top-8 slices plus "Other", the total in the middle, and tap-to-highlight. [selected] is the index of the
 * highlighted slice; the list below the chart highlights the same row.
 */
@Composable
fun DonutChart(
    slices: List<DonutSlice>,
    centreLabel: String,
    centreTotal: String,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val c = PennyTheme.colors
    val measurer = rememberTextMeasurer()
    val labelStyle = PennyTheme.type.s105.colored(c.muted)
    val totalStyle = PennyTheme.type.s12.colored(c.ink).copy(fontWeight = FontWeight.Medium)
    Canvas(
        modifier.size(DonutSize).semantics { this.contentDescription = contentDescription }
            .pointerInput(slices) {
                detectTapGestures { tap ->
                    onSelect(hitSlice(tap, Size(size.width.toFloat(), size.height.toFloat()), DonutHole.toPx(), slices)?.takeIf { it != selected })
                }
            },
    ) {
        val stroke = (size.minDimension - DonutHole.toPx()) / 2f
        val radius = size.minDimension / 2f - stroke / 2f
        val topLeft = Offset(center.x - radius, center.y - radius)
        if (slices.isEmpty()) {
            drawArc(c.track, 0f, FULL_CIRCLE, false, topLeft, Size(radius * 2, radius * 2), style = Stroke(stroke))
        }
        val gapDeg = Math.toDegrees((GAP_DP.dp.toPx() / radius).toDouble()).toFloat()
        var start = -QUARTER
        slices.forEachIndexed { i, s ->
            val sweep = s.hundredths / FULL_PERCENT * FULL_CIRCLE
            val gap = if (slices.size > 1 && sweep > gapDeg * 2) gapDeg else 0f
            val lift = if (i == selected) SELECT_LIFT.dp.toPx() else 0f
            val dim = selected != null && i != selected
            val color = c.donut[s.colorIndex.coerceIn(0, c.donut.lastIndex)].let { if (dim) it.copy(alpha = DIM_ALPHA) else it }
            drawArc(
                color,
                start + gap / 2,
                sweep - gap,
                false,
                Offset(topLeft.x - lift, topLeft.y - lift),
                Size((radius + lift) * 2, (radius + lift) * 2),
                style = Stroke(stroke + lift),
            )
            start += sweep
        }
        val label = measurer.measure(centreLabel, labelStyle)
        val total = measurer.measure(centreTotal, totalStyle)
        val block = label.size.height + total.size.height
        drawText(label, topLeft = Offset(center.x - label.size.width / 2f, center.y - block / 2f))
        drawText(total, topLeft = Offset(center.x - total.size.width / 2f, center.y - block / 2f + label.size.height))
    }
}

private const val FULL_PERCENT = 10_000f
private const val SELECT_LIFT = 3f
private const val DIM_ALPHA = 0.45f

private fun hitSlice(
    tap: Offset,
    size: Size,
    hole: Float,
    slices: List<DonutSlice>,
): Int? {
    val dx = tap.x - size.width / 2f
    val dy = tap.y - size.height / 2f
    val r = hypot(dx, dy)
    if (r < hole / 2f || r > size.minDimension / 2f) return null
    val angle = (Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + QUARTER + FULL_CIRCLE) % FULL_CIRCLE
    var acc = 0f
    slices.forEachIndexed { i, s ->
        acc += s.hundredths / FULL_PERCENT * FULL_CIRCLE
        if (angle <= acc) return i
    }
    return slices.lastIndex.takeIf { it >= 0 }
}

/** One account's pair of bars. */
data class AccountBar(val name: String, val expense: Money, val income: Money)

private val ChartHeight = 150.dp
private val ChartFoot = 34.dp

/** Expense (`neg`) and income (`pos`) side by side per account, with a y-axis whose labels never touch the bars. */
@Composable
fun AccountBarChart(
    bars: List<AccountBar>,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val c = PennyTheme.colors
    val measurer = rememberTextMeasurer()
    val axisStyle = PennyTheme.type.s95.colored(c.mutedDim)
    val nameStyle = PennyTheme.type.s95.colored(c.muted).copy(textAlign = TextAlign.Center)
    Canvas(modifier.fillMaxWidth().height(ChartHeight + ChartFoot).semantics { this.contentDescription = contentDescription }) {
        val highest = bars.maxOfOrNull { max(it.expense.minor, it.income.minor) } ?: 0L
        val ticks = AnalysisMath.niceTicks(highest, AXIS_TICKS)
        val axisMax = ticks.last().coerceAtLeast(1L)
        val labels = ticks.map { MoneyFormatter.formatRounded(Money(it)) }
        val padLeft = labels.maxOf { measurer.measure(it, axisStyle).size.width } + AXIS_GAP.dp.toPx()
        val base = ChartHeight.toPx()
        val usable = base - PAD_HEAD.dp.toPx()
        drawGrid(measurer, ticks, labels, axisStyle, padLeft, base, usable, axisMax, c.grid, c.axis)
        val groupWidth = (size.width - padLeft) / max(bars.size, 1)
        val barWidth = min(BAR_DP.dp.toPx(), groupWidth / 3f)
        val gap = BAR_GAP.dp.toPx()
        bars.forEachIndexed { i, bar ->
            val cx = padLeft + i * groupWidth + groupWidth / 2f
            drawBar(cx - barWidth - gap / 2f, base, bar.expense.minor, axisMax, usable, barWidth, c.neg)
            drawBar(cx + gap / 2f, base, bar.income.minor, axisMax, usable, barWidth, c.pos)
            val name = measurer.measure(
                bar.name,
                nameStyle,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = max(groupWidth.toInt() - 2, 0)),
            )
            drawText(name, topLeft = Offset(cx - name.size.width / 2f, base + NAME_GAP.dp.toPx()))
        }
    }
}

private const val AXIS_TICKS = 5
private const val AXIS_GAP = 6f
private const val BAR_DP = 11f
private const val BAR_GAP = 2f
private const val NAME_GAP = 6f
private const val BAR_RADIUS = 2.5f
private const val MIN_BAR = 2f

private fun DrawScope.drawGrid(
    measurer: TextMeasurer,
    ticks: List<Long>,
    labels: List<String>,
    style: TextStyle,
    padLeft: Float,
    base: Float,
    usable: Float,
    axisMax: Long,
    grid: Color,
    axis: Color,
) {
    ticks.forEachIndexed { i, t ->
        val y = base - t.toFloat() / axisMax * usable
        drawLine(if (i == 0) axis else grid, Offset(padLeft, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
        val text = measurer.measure(labels[i], style)
        drawText(text, topLeft = Offset(padLeft - AXIS_GAP.dp.toPx() - text.size.width, y - text.size.height / 2f))
    }
}

private fun DrawScope.drawBar(
    x: Float,
    base: Float,
    value: Long,
    axisMax: Long,
    usable: Float,
    width: Float,
    color: Color,
) {
    if (value <= 0L) return
    val height = max(MIN_BAR.dp.toPx(), value.toFloat() / axisMax * usable)
    drawRoundRect(color, Offset(x, base - height), Size(width, height), CornerRadius(BAR_RADIUS.dp.toPx()))
}

/**
 * A thin daily line with round-number y ticks and x labels at start, middle and end only (the first and last are anchored so
 * they are never clipped). A single point is drawn as a dot; an all-zero series sits on the baseline.
 */
@Composable
fun FlowLineChart(
    values: List<Money>,
    startLabel: String,
    middleLabel: String,
    endLabel: String,
    color: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val c = PennyTheme.colors
    val measurer = rememberTextMeasurer()
    val axisStyle = PennyTheme.type.s95.colored(c.mutedDim)
    val xStyle = PennyTheme.type.s95.colored(c.muted)
    Canvas(modifier.fillMaxWidth().height(ChartHeight + FLOW_FOOT.dp).semantics { this.contentDescription = contentDescription }) {
        val highest = values.maxOfOrNull { it.minor } ?: 0L
        val ticks = AnalysisMath.niceTicks(highest, FLOW_TICKS)
        val axisMax = ticks.last().coerceAtLeast(1L)
        val labels = ticks.map { MoneyFormatter.formatRounded(Money(it)) }
        val padLeft = labels.maxOf { measurer.measure(it, axisStyle).size.width } + AXIS_GAP.dp.toPx()
        val padRight = DOT_DP.dp.toPx() + 2.dp.toPx()
        val base = ChartHeight.toPx()
        val usable = base - PAD_HEAD.dp.toPx()
        drawGrid(measurer, ticks, labels, axisStyle, padLeft, base, usable, axisMax, c.grid, c.axis)
        val step = if (values.size > 1) (size.width - padLeft - padRight) / (values.size - 1) else 0f
        val points = values.mapIndexed { i, v -> Offset(padLeft + i * step, base - v.minor.toFloat() / axisMax * usable) }
        val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (values.size <= MAX_DOTS) {
            points.forEach { p ->
                drawCircle(c.surface, DOT_DP.dp.toPx(), p)
                drawCircle(color, DOT_DP.dp.toPx(), p, style = Stroke(1.5.dp.toPx()))
            }
        }
        val labelY = base + X_LABEL_GAP.dp.toPx()
        val first = measurer.measure(startLabel, xStyle)
        val last = measurer.measure(endLabel, xStyle)
        val mid = measurer.measure(middleLabel, xStyle)
        drawText(first, topLeft = Offset(padLeft, labelY))
        drawText(last, topLeft = Offset(size.width - last.size.width, labelY))
        val midX = points[points.size / 2].x - mid.size.width / 2f
        if (midX > padLeft + first.size.width && midX + mid.size.width < size.width - last.size.width) drawText(mid, topLeft = Offset(midX, labelY))
    }
}

private const val FLOW_FOOT = 26
private const val FLOW_TICKS = 4
private const val DOT_DP = 2.4f
private const val MAX_DOTS = 40
private const val X_LABEL_GAP = 6f

/** Weekday header plus the Sun–Sat grid of per-day amounts; heat steps tint the cell, today is outlined, empty days are dimmed. */
@Composable
fun FlowCalendar(
    cells: List<CalendarCell>,
    weekdays: List<String>,
    monthLabel: (CalendarCell) -> String,
    dayDescription: (CalendarCell) -> String,
    today: java.time.LocalDate,
    negative: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = PennyTheme.colors
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = PennyTheme.spacing.s6)) {
            weekdays.forEach {
                BasicText(it, style = PennyTheme.type.s95.colored(c.muted).copy(textAlign = TextAlign.Center), modifier = Modifier.weight(1f))
            }
        }
        Column(Modifier.fillMaxWidth()) {
            cells.chunked(WEEK).forEachIndexed { row, week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEachIndexed { col, cell ->
                        CalendarCellView(
                            cell,
                            monthLabel(cell),
                            dayDescription(cell),
                            cell.day == today,
                            negative,
                            edgeTop = row == 0,
                            edgeLeft = col == 0,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private const val WEEK = 7
private const val HEAT_ALPHA = 0.32f

@Composable
private fun CalendarCellView(
    cell: CalendarCell,
    month: String,
    description: String,
    isToday: Boolean,
    negative: Boolean,
    edgeTop: Boolean,
    edgeLeft: Boolean,
    modifier: Modifier,
) {
    val c = PennyTheme.colors
    val heat = if (cell.intensity > 0) c.heat[(cell.intensity - 1).coerceIn(0, c.heat.lastIndex)].copy(alpha = HEAT_ALPHA) else Color.Transparent
    val empty = cell.day == null
    Column(
        modifier.heightIn(min = 42.dp).background(heat)
            .drawBehind {
                // Right and bottom hairlines on every cell, plus top/left on the grid's edge: one line between neighbours, like the comp.
                val w = 0.5.dp.toPx()
                drawLine(c.divider, Offset(size.width - w / 2, 0f), Offset(size.width - w / 2, size.height), w)
                drawLine(c.divider, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
                if (edgeTop) drawLine(c.divider, Offset(0f, w / 2), Offset(size.width, w / 2), w)
                if (edgeLeft) drawLine(c.divider, Offset(w / 2, 0f), Offset(w / 2, size.height), w)
                if (isToday) drawRect(c.accent, style = Stroke(1.dp.toPx()))
            }
            .padding(horizontal = 5.dp, vertical = 4.dp)
            .semantics { if (!empty) contentDescription = description },
    ) {
        if (!empty) {
            BasicText(
                if (month.isEmpty()) "${cell.day?.dayOfMonth}" else "${cell.day?.dayOfMonth} $month",
                style = PennyTheme.type.s95.colored(c.mutedDim),
                maxLines = 1,
            )
            val amount = if (cell.amount.isZero) "·" else (if (negative) "−" else "") + AnalysisMath.abbreviate(cell.amount)
            BasicText(
                amount,
                style = PennyTheme.type.s95.colored(
                    if (cell.amount.isZero) {
                        c.mutedDim
                    } else if (negative) {
                        c.neg
                    } else {
                        c.pos
                    },
                ),
                modifier = Modifier.padding(top = PennyTheme.spacing.s2),
                maxLines = 1,
            )
        }
    }
}

/** Small filled square used by the legends. */
@Composable
fun Swatch(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(9.dp).background(color, RoundedCornerShape(PennyTheme.radii.r4 / 2)))
}
