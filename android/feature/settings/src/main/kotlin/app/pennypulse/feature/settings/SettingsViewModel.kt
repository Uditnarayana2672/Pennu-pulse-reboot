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
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.TxnLinkStore
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.DataEraser
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.settings.ExportFormat
import app.pennypulse.domain.settings.Preference
import app.pennypulse.domain.settings.SettingsProblem
import app.pennypulse.domain.sms.SmsLogging
import app.pennypulse.domain.sms.SmsLoggingState
import app.pennypulse.domain.theme.ThemeId
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.time.LocalTime
import java.time.ZoneOffset
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
    profiles: ProfileReader,
    themes: ThemePreference,
    afterLogPrefs: AfterLogPreferences,
    chatLook: ChatPreferences,
    consent: CloudConsent,
    learned: LearnedPreferences,
    memory: MemoryStore,
    spendChoices: SpendChoiceStore,
    txnLinks: TxnLinkStore,
    private val chats: ChatStore,
    categories: CategoryReader,
    accounts: AccountReader,
    private val eraser: DataEraser,
    private val smsLogging: SmsLogging,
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

/** Settings → Penny AI → Chat background (step 5): see-through by default, written through `set_preference`. */
    val chatBackground = chatLook.background.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChatBackground.TRANSLUCENT)

    fun setChatBackground(background: ChatBackground) {
        viewModelScope.launch { actions.run<Unit>(SetPreferenceAction.NAME, Preference.ChatLook(background)) }
    }

    /** Settings → Penny AI → question log (PP-D60, on by default), written through `set_preference`. */
    val questionLog = consent.questionLog.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setQuestionLog(on: Boolean) {
        viewModelScope.launch { actions.run<Unit>(SetPreferenceAction.NAME, Preference.QuestionLog(on)) }
    }

    /** Settings → Penny AI → Things Penny knows about you: how many, for the row (the list is its own screen). */
    val known = knownAboutUser(memory, learned, categories, accounts, ZoneOffset.UTC, spendChoices, txnLinks).map { it.count }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /**
     * Deleting the chats changes only Penny's own memory on this phone, never Records, so it calls the port directly rather than an
     * action (step 5 design note for Udit).
     */
    fun deleteChats() {
        viewModelScope.launch {
            chats.deleteAll()
            outgoing.send(SettingsEvent.ChatsDeleted)
        }
    }

    val sms = smsLogging.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SmsLoggingState())

    /** A phone setting, not money data, so like deleting chats it calls the port directly. */
    fun setSms(on: Boolean) {
        viewModelScope.launch { smsLogging.setEnabled(on) }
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

    data object ChatsDeleted : SettingsEvent
}

/** One learned preference as Settings lists it: the word and the category or account it now points to. */
data class LearnedRow(val id: String, val word: String, val target: String)
