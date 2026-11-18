package app.pennypulse.feature.settings

import android.content.res.Resources
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.settings.ChangeSalaryDateAction
import app.pennypulse.core.actions.settings.DeleteAllDataAction
import app.pennypulse.core.actions.settings.ExportDataAction
import app.pennypulse.core.actions.settings.SetPreferenceAction
import app.pennypulse.core.backup.BackupCoordinator
import app.pennypulse.core.backup.BackupPreferences
import app.pennypulse.domain.port.DataEraser
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.settings.ExportFormat
import app.pennypulse.domain.settings.Preference
import app.pennypulse.domain.settings.SettingsProblem
import app.pennypulse.domain.theme.ThemeId
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    profiles: ProfileReader,
    themes: ThemePreference,
    afterLogPrefs: AfterLogPreferences,
    private val eraser: DataEraser,
    private val actions: ActionExecutor,
    val backups: BackupCoordinator,
    val preferences: BackupPreferences,
) : ViewModel() {
    val theme = themes.theme.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeId.MIDNIGHT)

    fun setTheme(id: ThemeId) {
        viewModelScope.launch { actions.run<Unit>(SetPreferenceAction.NAME, Preference.Theme(id)) }
    }

    /** Settings → After you log (S4-C8). Stored on the phone with the theme, written through `set_preference` like it. */
    val afterLog = afterLogPrefs.prefs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AfterLogPrefs())

    fun setAfterLog(prefs: AfterLogPrefs) {
        viewModelScope.launch { actions.run<Unit>(SetPreferenceAction.NAME, Preference.AfterLog(prefs)) }
    }

    val profile = profiles.profile.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val backup = preferences.state

    /** Why the last write was refused; the screen turns it into words with [settingsErrorText]. */
    val error = MutableStateFlow<PennyError?>(null)
    val busy = MutableStateFlow(false)
    private val outgoing = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = outgoing.receiveAsFlow()

    fun update(preference: Preference) = perform<Unit>(SetPreferenceAction.NAME, preference) {}

    /** Saves "Remind me at"; `set_preference` also arms (or cancels) the daily notification. */
    fun setReminder(at: LocalTime?) = update(Preference.ReminderAt(at))

    fun salaryDay(day: Int) = perform<Unit>(ChangeSalaryDateAction.NAME, day) { outgoing.send(SettingsEvent.Saved) }

    fun export(csv: Boolean) =
        perform<File>(ExportDataAction.NAME, if (csv) ExportFormat.CSV else ExportFormat.JSON) { outgoing.send(SettingsEvent.Export(it)) }

    suspend fun counts() = eraser.counts()

    /** The typed "DELETE" sheet is the confirmation (S-G-10). A Drive failure leaves local data intact; the user can retry. */
    fun delete(
        confirmation: String,
        deleteDrive: Boolean,
    ) {
        if (busy.value) return
        if (confirmation != "DELETE") {
            error.value = PennyError.Validation(mapOf(SettingsProblem.FIELD to SettingsProblem.TYPE_DELETE.key))
            return
        }
        perform<Unit>(DeleteAllDataAction.NAME, deleteDrive, ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)) {
            outgoing.send(SettingsEvent.Deleted)
        }
    }

    fun dismissError() {
        error.value = null
    }

    /** Every write goes through the executor (S1-C2). */
    private fun <O> perform(
        name: ActionName,
        input: Any,
        ctx: ActionContext = ActionContext.MANUAL,
        onOk: suspend (O) -> Unit,
    ) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                when (val result = actions.run<O>(name, input, ctx)) {
                    is PennyResult.Ok -> onOk(result.value)
                    is PennyResult.Err -> error.value = result.error
                }
            } finally {
                busy.value = false
            }
        }
    }
}

/** A refused settings write in words: each rule as the repository used to say it; anything else "Could not save" (as before). */
fun settingsErrorText(
    error: PennyError,
    res: Resources,
): String {
    val problem = SettingsProblem.fromKey((error as? PennyError.Validation)?.fields?.get(SettingsProblem.FIELD))
    return res.getString(
        when (problem) {
            SettingsProblem.QUIET_HOURS_PAIR -> R.string.settings_quiet_hours_pair
            SettingsProblem.SALARY_DAY_INVALID -> R.string.settings_salary_day_invalid
            SettingsProblem.NO_BUDGET -> R.string.settings_no_budget
            SettingsProblem.NO_CURRENT_PERIOD -> R.string.settings_no_current_period
            SettingsProblem.TYPE_DELETE -> R.string.settings_type_delete
            null -> R.string.settings_could_not_save
        },
    )
}

sealed interface SettingsEvent {
    data class Export(val file: File) : SettingsEvent

    data object Deleted : SettingsEvent

    data object Saved : SettingsEvent
}
