package app.pennypulse.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * An entry's date and time (Udit, 19 Dec 2026): a month calendar, then an analog clock dial — hours, then minutes — with am/pm.
 * Days after [today] can't be picked: an entry can't happen in the future (TransactionProblem.FUTURE_DATE).
 */
@Composable
fun DateTimeDialog(initialDate: LocalDate, initialTime: LocalTime, today: LocalDate, onSave: (LocalDate, LocalTime) -> Unit, onDismiss: () -> Unit) {
    var date by remember { mutableStateOf(initialDate) }
    var hour by remember { mutableIntStateOf(initialTime.hour) }
    var minute by remember { mutableIntStateOf(initialTime.minute) }
    var tab by remember { mutableIntStateOf(0) }
    var pickingMinutes by remember { mutableStateOf(false) }
    val title = stringResource(R.string.when_title)
    PennyDialog(title, onDismiss) {
        DialogHeader(title, onDismiss)
        Segmented(listOf(stringResource(R.string.when_date), stringResource(R.string.when_time)), tab, { tab = it }, Modifier.fillMaxWidth())
        Box(Modifier.padding(top = PennyTheme.spacing.s14)) {
            if (tab == 0) {
                MonthCalendar(date, today) {
                    date = it
                    tab = 1
                }
            } else {
                ClockFace(hour, minute, pickingMinutes, onPickMinutes = { pickingMinutes = it }, onHour = {
                    hour = it
                    pickingMinutes = true
                }, onMinute = { minute = it })
            }
        }
        Row(Modifier.padding(top = PennyTheme.spacing.s16), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s10)) {
            PennyButton(stringResource(R.string.when_cancel), onDismiss, Modifier.weight(1f), style = ButtonStyle.Secondary, size = ButtonSize.Compact)
            PennyButton(stringResource(R.string.when_save), { onSave(date, LocalTime.of(hour, minute)) }, Modifier.weight(1f), size = ButtonSize.Compact)
        }
    }
}

@Composable
private fun MonthCalendar(selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val c = PennyTheme.colors
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    val locale = Locale.getDefault()
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HeaderChevron("chevron-left", stringResource(R.string.when_prev_month), enabled = true) { month = month.minusMonths(1) }
            BasicText(
                "${month.month.getDisplayName(TextStyle.FULL, locale)} ${month.year}",
                style = PennyTheme.type.s14.medium().colored(c.ink).copy(textAlign = TextAlign.Center),
                modifier = Modifier.weight(1f),
            )
            HeaderChevron("chevron-right", stringResource(R.string.when_next_month), enabled = month < YearMonth.from(today)) { month = month.plusMonths(1) }
        }
        Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s8)) {
            DayOfWeek.entries.forEach { d ->
                BasicText(
                    d.getDisplayName(TextStyle.NARROW, locale),
                    style = PennyTheme.type.s11.colored(c.mutedDim).copy(textAlign = TextAlign.Center),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val lead = month.atDay(1).dayOfWeek.value - 1
        val cells = lead + month.lengthOfMonth()
        for (week in 0 until (cells + DAYS_IN_WEEK - 1) / DAYS_IN_WEEK) {
            Row(Modifier.fillMaxWidth().padding(top = PennyTheme.spacing.s4)) {
                for (col in 0 until DAYS_IN_WEEK) {
                    val n = week * DAYS_IN_WEEK + col - lead + 1
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        if (n in 1..month.lengthOfMonth()) DayCell(month.atDay(n), selected, today, onPick)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, selected: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val c = PennyTheme.colors
    val isSelected = day == selected
    val future = day.isAfter(today)
    val base = Modifier.size(DAY_SIZE).semantics { this.selected = isSelected }
    val shaped = when {
        isSelected -> base.background(c.accent, CircleShape)
        day == today -> base.border(PennyTheme.spacing.s1, c.hairlineStrong, CircleShape)
        else -> base
    }
    Box(
        shaped.then(if (future) Modifier else Modifier.clickable(role = Role.Button) { onPick(day) }),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            day.dayOfMonth.toString(),
            style = PennyTheme.type.s13.colored(
                when {
                    isSelected -> c.onAccent
                    future -> c.mutedDim.copy(alpha = FUTURE_ALPHA)
                    else -> c.ink
                },
            ),
        )
    }
}

/** The readout (hour and minute tap to choose which the dial sets, am/pm beside) over the dial itself. */
@Composable
private fun ClockFace(hour: Int, minute: Int, minutes: Boolean, onPickMinutes: (Boolean) -> Unit, onHour: (Int) -> Unit, onMinute: (Int) -> Unit) {
    val c = PennyTheme.colors
    val pm = hour >= NOON
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s4)) {
            ReadoutPart(twelve(hour).toString(), !minutes) { onPickMinutes(false) }
            BasicText(":", style = PennyTheme.type.s36.colored(c.muted))
            ReadoutPart(minute.toString().padStart(2, '0'), minutes) { onPickMinutes(true) }
            Segmented(
                listOf(stringResource(R.string.when_am), stringResource(R.string.when_pm)),
                if (pm) 1 else 0,
                { i -> onHour(hour % NOON + if (i == 1) NOON else 0).also { onPickMinutes(minutes) } },
                Modifier.padding(start = PennyTheme.spacing.s10),
            )
        }
        Dial(
            if (minutes) minute / MINUTE_STEP % TICKS else twelve(hour) % TICKS,
            labels = if (minutes) {
                (0 until TICKS).map { (it * MINUTE_STEP).toString().padStart(2, '0') }
            } else {
                (0 until TICKS).map {
                    if (it ==
                        0
                    ) {
                        "12"
                    } else {
                        "$it"
                    }
                }
            },
            description = stringResource(if (minutes) R.string.when_dial_minutes else R.string.when_dial_hours),
            modifier = Modifier.padding(top = PennyTheme.spacing.s14),
            onDrag = { tick ->
                if (minutes) onMinute(tick * MINUTE_STEP) else onHour(tick % TICKS + if (pm) NOON else 0)
            },
            onRelease = { if (!minutes) onPickMinutes(true) },
        )
    }
}

@Composable
private fun ReadoutPart(text: String, active: Boolean, onClick: () -> Unit) {
    val c = PennyTheme.colors
    BasicText(
        text,
        style = PennyTheme.type.s36.colored(if (active) c.ink else c.muted),
        modifier = Modifier
            .background(if (active) c.fillSelected else c.fillSubtle, RoundedCornerShape(PennyTheme.radii.r10))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = PennyTheme.spacing.s10, vertical = PennyTheme.spacing.s2),
    )
}

/** The analog face: twelve marks around a circle, a hand to the chosen one. Tap or drag anywhere on it. */
@Composable
private fun Dial(selected: Int, labels: List<String>, description: String, modifier: Modifier, onDrag: (Int) -> Unit, onRelease: () -> Unit) {
    val c = PennyTheme.colors
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side: Dp = minOf(maxWidth, DIAL_MAX)
        val tickOf = { o: Offset, sizePx: Float ->
            val a = atan2(o.x - sizePx / 2, sizePx / 2 - o.y)
            (((a / (2 * PI)) * TICKS).roundToInt() + TICKS) % TICKS
        }
        Box(
            Modifier.size(side)
                .background(c.fillSubtle, CircleShape)
                .semantics { contentDescription = description }
                .pointerInput(Unit) {
                    detectTapGestures { o ->
                        onDrag(tickOf(o, size.width.toFloat()))
                        onRelease()
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(onDragEnd = onRelease) { change, _ -> onDrag(tickOf(change.position, size.width.toFloat())) }
                },
        ) {
            val accent = c.accent
            Canvas(Modifier.size(side)) {
                val center = Offset(size.width / 2, size.height / 2)
                val r = size.width / 2 * LABEL_RING
                val a = selected * 2 * PI / TICKS
                val tip = Offset(center.x + (r * sin(a)).toFloat(), center.y - (r * cos(a)).toFloat())
                drawLine(accent, center, tip, strokeWidth = HAND_WIDTH.toPx(), cap = StrokeCap.Round)
                drawCircle(accent, radius = HUB.toPx(), center = center)
                drawCircle(accent, radius = KNOB.toPx(), center = tip)
            }
            labels.forEachIndexed { i, label ->
                val a = i * 2 * PI / TICKS
                val r = side.value / 2 * LABEL_RING
                val x = side.value / 2 + (r * sin(a)).toFloat() - KNOB.value
                val y = side.value / 2 - (r * cos(a)).toFloat() - KNOB.value
                Box(Modifier.offset { IntOffset(x.dp.roundToPx(), y.dp.roundToPx()) }.size(KNOB * 2), contentAlignment = Alignment.Center) {
                    BasicText(label, style = PennyTheme.type.s13.colored(if (i == selected) c.onAccent else c.ink))
                }
            }
        }
    }
}

private fun twelve(hour: Int) = (hour % NOON).let { if (it == 0) NOON else it }

private const val DAYS_IN_WEEK = 7
private const val NOON = 12
private const val TICKS = 12
private const val LABEL_RING = 0.80f
private const val FUTURE_ALPHA = 0.5f
private val DAY_SIZE = 34.dp
private val DIAL_MAX = 248.dp
private val HAND_WIDTH = 2.dp
private val HUB = 4.dp
private val KNOB = 17.dp
