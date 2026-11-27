package app.pennypulse.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.R
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.domain.behaviour.Daypart
import app.pennypulse.domain.behaviour.StatedTime
import app.pennypulse.domain.behaviour.StoredTime
import app.pennypulse.domain.behaviour.TimeBasis
import java.time.LocalTime

/**
 * The hour grid (12-hour labels) and five-minute grid of the Settings reminder sheet, shared so the entry time sheet looks the same
 * (P17 part B, Udit's choice: reuse the reminder grid). [minute] is a multiple of [MINUTE_STEP].
 */
@Composable
fun TimeGrid(hour: Int, minute: Int, onHour: (Int) -> Unit, onMinute: (Int) -> Unit, hourLabel: String, minuteLabel: String) {
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12)) {
        FieldLabel(hourLabel, bottomSpace = 0.dp)
        Grid((0 until HOURS).toList(), COLUMNS) { h, cellModifier ->
            ChoiceCell(hourText(h), selected = h == hour, onClick = { onHour(h) }, modifier = cellModifier, description = "${hourText(h)} hour")
        }
        FieldLabel(minuteLabel, bottomSpace = 0.dp)
        Grid((0 until MINUTES step MINUTE_STEP).toList(), COLUMNS) { m, cellModifier ->
            ChoiceCell(":%02d".format(m), selected = m == minute, onClick = { onMinute(m) }, modifier = cellModifier, description = "$m minutes")
        }
    }
}

/** "When did you pay?": the shared grid, Save, and "Time unknown" (LLD 23 §4.1: tapping the time line opens it). */
@Composable
fun EntryTimeSheet(initial: LocalTime?, onSave: (LocalTime) -> Unit, onUnknown: () -> Unit, onDismiss: () -> Unit) {
    var hour by rememberSaveable { mutableIntStateOf(initial?.hour ?: DEFAULT_HOUR) }
    var minute by rememberSaveable { mutableIntStateOf(initial?.minute?.let { it - it % MINUTE_STEP } ?: 0) }
    val chosen = LocalTime.of(hour, minute)
    PennySheet(onDismiss) {
        SheetHeader("calendar", stringResource(R.string.ui_time_title), stringResource(R.string.ui_time_sub))
        Column(Modifier.padding(PennyTheme.spacing.s20), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12)) {
            BasicText(clockText(chosen), style = PennyTheme.type.s15.medium())
            TimeGrid(hour, minute, { hour = it }, { minute = it }, stringResource(R.string.ui_time_hour), stringResource(R.string.ui_time_minute))
            PennyButton(stringResource(R.string.ui_time_save), { onSave(chosen) }, Modifier.fillMaxWidth(), size = ButtonSize.Compact)
            PennyButton(
                stringResource(R.string.ui_time_unknown_button),
                onUnknown,
                Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s8),
                style = ButtonStyle.Secondary,
                size = ButtonSize.Compact,
            )
        }
    }
}

/**
 * The one small line under an entry's date (LLD 23 §4.1, approved sketch): "1:05 pm · from logging time", "Around 1 pm · from your
 * words", "Time unknown". Tapping it opens [EntryTimeSheet]. The 48dp touch target overflows the 20dp line, like the date chip.
 */
@Composable
fun EntryTimeLine(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.ui_time_change, text)
    Box(modifier.height(LINE_HEIGHT), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier.requiredHeight(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(text, style = PennyTheme.type.s11.colored(PennyTheme.colors.mutedDim))
        }
    }
}

/** The line's words for a stored row. A clock is shown only when the basis has one; a part of the day only from the user's words. */
@Composable
fun timeLineText(time: StoredTime): String {
    val clock = time.clock
    val daypart = time.daypart
    return when {
        clock != null && time.basis == TimeBasis.SOURCE_EXACT -> stringResource(R.string.ui_time_from_bank, clockText(clock))
        clock != null && time.basis == TimeBasis.USER_EXACT -> stringResource(R.string.ui_time_from_you, clockText(clock))
        clock != null && time.basis == TimeBasis.USER_APPROX -> stringResource(R.string.ui_time_around_words, clockText(clock))
        clock != null && time.basis == TimeBasis.ALERT_ARRIVAL -> stringResource(R.string.ui_time_from_alert, clockText(clock))
        clock != null -> stringResource(R.string.ui_time_from_logging, clockText(clock))
        daypart != null -> stringResource(R.string.ui_time_daypart_words, daypartText(daypart))
        else -> stringResource(R.string.ui_time_unknown)
    }
}

/** The line for a row not saved yet (the review form): what the user's words said, or nothing to show. */
@Composable
fun timeLineText(stated: StatedTime?, daypart: Daypart?): String? = when (stated) {
    is StatedTime.Exact -> stringResource(R.string.ui_time_from_you, clockText(stated.time))
    is StatedTime.Approx -> stringResource(R.string.ui_time_around_words, clockText(stated.time))
    StatedTime.JustNow -> stringResource(R.string.ui_time_just_now)
    null -> daypart?.let { stringResource(R.string.ui_time_daypart_words, daypartText(it)) }
}

@Composable
private fun daypartText(part: Daypart): String = stringResource(
    when (part) {
        Daypart.MORNING -> R.string.ui_daypart_morning
        Daypart.LUNCH -> R.string.ui_daypart_lunch
        Daypart.AFTERNOON -> R.string.ui_daypart_afternoon
        Daypart.EVENING -> R.string.ui_daypart_evening
        Daypart.DINNER -> R.string.ui_daypart_dinner
        Daypart.NIGHT -> R.string.ui_daypart_night
    },
)

/** "1:05 pm", "12 am" style, as the reminder grid labels hours. */
fun clockText(t: LocalTime): String {
    val h = if (t.hour % 12 == 0) 12 else t.hour % 12
    val suffix = if (t.hour < 12) "am" else "pm"
    return if (t.minute == 0) "$h $suffix" else "$h:%02d $suffix".format(t.minute)
}

@Composable
private fun <T> Grid(items: List<T>, columns: Int, cell: @Composable (T, Modifier) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s6)) {
                row.forEach { cell(it, Modifier.weight(1f)) }
            }
        }
    }
}

private fun hourText(h: Int): String = "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "am" else "pm"}"

private val LINE_HEIGHT = 20.dp
private const val DEFAULT_HOUR = 13
private const val HOURS = 24
private const val MINUTES = 60
const val MINUTE_STEP = 5
private const val COLUMNS = 6
