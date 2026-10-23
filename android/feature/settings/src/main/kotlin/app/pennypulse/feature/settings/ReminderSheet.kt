package app.pennypulse.feature.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.pennypulse.core.ui.components.ButtonSize
import app.pennypulse.core.ui.components.ButtonStyle
import app.pennypulse.core.ui.components.ChoiceCell
import app.pennypulse.core.ui.components.FieldLabel
import app.pennypulse.core.ui.components.PennyButton
import app.pennypulse.core.ui.components.PennySheet
import app.pennypulse.core.ui.components.SheetHeader
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.core.ui.theme.colored
import app.pennypulse.core.ui.theme.medium
import app.pennypulse.domain.reminder.ReminderPlanner
import java.time.LocalTime

/**
 * "Remind me at": an hour grid (12-hour labels) and a five-minute grid. Saving asks for the notification permission first on
 * Android 13+, because a reminder that cannot be shown is worse than none.
 */
@Composable
fun ReminderSheet(initial: LocalTime?, quietStart: LocalTime?, quietEnd: LocalTime?, onSave: (LocalTime?) -> Unit, onDismiss: () -> Unit) {
    val c = PennyTheme.colors
    val context = LocalContext.current
    var hour by rememberSaveable { mutableIntStateOf(initial?.hour ?: DEFAULT_HOUR) }
    var minute by rememberSaveable { mutableIntStateOf(initial?.minute?.let { it - it % MINUTE_STEP } ?: 0) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val chosen = LocalTime.of(hour, minute)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onSave(chosen) else denied = true
    }
    PennySheet(onDismiss) {
        SheetHeader("bell", stringResource(R.string.reminder), stringResource(R.string.reminder_sheet_sub))
        Column(Modifier.padding(PennyTheme.spacing.s20), verticalArrangement = Arrangement.spacedBy(PennyTheme.spacing.s12)) {
            BasicText(stringResource(R.string.reminder_every_day, ReminderPlanner.label(chosen)), style = PennyTheme.type.s15.medium())
            FieldLabel(stringResource(R.string.reminder_hour), bottomSpace = 0.dp)
            Grid((0 until HOURS).toList(), COLUMNS) { h, cellModifier ->
                ChoiceCell(hourLabel(h), selected = h == hour, onClick = { hour = h }, modifier = cellModifier, description = "${hourLabel(h)} hour")
            }
            FieldLabel(stringResource(R.string.reminder_minute), bottomSpace = 0.dp)
            Grid((0 until MINUTES step MINUTE_STEP).toList(), COLUMNS) { m, cellModifier ->
                ChoiceCell(":%02d".format(m), selected = m == minute, onClick = { minute = m }, modifier = cellModifier, description = "$m minutes")
            }
            if (ReminderPlanner.inQuietHours(chosen, quietStart, quietEnd)) {
                BasicText(stringResource(R.string.reminder_in_quiet), style = PennyTheme.type.s12.colored(c.warn))
            }
            if (denied) {
                BasicText(stringResource(R.string.reminder_denied), style = PennyTheme.type.s12.colored(c.warn))
                PennyButton(
                    stringResource(R.string.reminder_open_settings),
                    { context.openNotificationSettings() },
                    Modifier.fillMaxWidth(),
                    style = ButtonStyle.Secondary,
                    size = ButtonSize.Compact,
                )
            }
            PennyButton(stringResource(R.string.save), {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !context.canPostNotifications()) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onSave(chosen)
                }
            }, Modifier.fillMaxWidth(), size = ButtonSize.Compact)
            if (initial != null) {
                PennyButton(
                    stringResource(R.string.reminder_off),
                    { onSave(null) },
                    Modifier.fillMaxWidth().padding(bottom = PennyTheme.spacing.s8),
                    style = ButtonStyle.Secondary,
                    size = ButtonSize.Compact,
                )
            }
        }
    }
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

private fun hourLabel(h: Int): String = "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "am" else "pm"}"

private fun Context.canPostNotifications(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
        NotificationManagerCompat.from(this).areNotificationsEnabled()

private fun Context.openNotificationSettings() {
    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
}

private const val DEFAULT_HOUR = 21
private const val HOURS = 24
private const val MINUTES = 60
private const val MINUTE_STEP = 5
private const val COLUMNS = 6
