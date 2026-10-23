package app.pennypulse.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.backup.BackupCoordinator
import app.pennypulse.core.backup.BackupPreferences
import app.pennypulse.core.data.ThemeStore
import app.pennypulse.core.data.export.DataExporter
import app.pennypulse.core.data.settings.SalaryDateService
import app.pennypulse.core.data.settings.SettingsRepository
import app.pennypulse.core.database.entity.ProfileEntity
import app.pennypulse.domain.reminder.ReminderPlanner
import app.pennypulse.domain.reminder.ReminderScheduler
import app.pennypulse.domain.repo.AppLockRepository
import app.pennypulse.domain.theme.ThemeId
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.LocalTime
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    private val salary: SalaryDateService,
    private val exporter: DataExporter,
    private val lock: AppLockRepository,
    val backups: BackupCoordinator,
    val preferences: BackupPreferences,
    private val themes: ThemeStore,
    private val reminders: ReminderScheduler,
) : ViewModel() {
    val theme = themes.theme.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeId.MIDNIGHT)

    fun setTheme(id: ThemeId) {
        viewModelScope.launch { themes.set(id) }
    }

    val profile = repository.profile.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val backup = preferences.state
    val error = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    private val outgoing = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = outgoing.receiveAsFlow()

    fun update(transform: (ProfileEntity) -> ProfileEntity) = run { repository.edit(transform) }

    /** Saves "Remind me at" and arms (or cancels) the daily notification. */
    fun setReminder(at: LocalTime?) = run {
        repository.edit { it.copy(notifyTimeLocal = at?.let(ReminderPlanner::store)) }
        reminders.schedule(at)
    }
    fun salaryDay(day: Int) = run {
        salary.updateSalaryDate(day)
        outgoing.send(SettingsEvent.Saved)
    }
    fun export(csv: Boolean) = run { outgoing.send(SettingsEvent.Export(if (csv) exporter.exportCsv() else exporter.exportJson())) }
    suspend fun counts() = repository.counts()
    fun delete(confirmation: String, deleteDrive: Boolean) = run {
        require(confirmation == "DELETE") { "Type DELETE to confirm" }
        // Remote failure leaves local data intact; the user can retry or choose local deletion only.
        backups.eraseData(deleteDrive) {
            repository.deleteAll(confirmation)
            lock.disable()
            preferences.clear()
        }
        outgoing.send(SettingsEvent.Deleted)
    }
    fun dismissError() {
        error.value = null
    }
    private fun run(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) {
                error.value = failure.message ?: "Could not save"
            } finally {
                busy.value = false
            }
        }
    }
}

sealed interface SettingsEvent {
    data class Export(val file: File) : SettingsEvent
    data object Deleted : SettingsEvent
    data object Saved : SettingsEvent
}
