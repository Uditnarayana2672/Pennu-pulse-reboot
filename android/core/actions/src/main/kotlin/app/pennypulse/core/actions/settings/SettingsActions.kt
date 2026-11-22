package app.pennypulse.core.actions.settings

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.port.DataEraser
import app.pennypulse.domain.port.DataExporter
import app.pennypulse.domain.port.ProfileWriter
import app.pennypulse.domain.port.SalaryDateChanger
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.reminder.ReminderScheduler
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.settings.ExportFormat
import app.pennypulse.domain.settings.Preference
import app.pennypulse.domain.settings.ProfilePreference
import java.io.File

private fun spec(
    name: ActionName,
    kind: ActionKind,
    outputFields: List<OutputField> = emptyList(),
) = ActionSpec(name, kind, FeatureKey.SCREENS_ALL, lockSafe = false, outputFields = outputFields)

/**
 * `set_preference` (LLD 04 §5): the theme, or one profile field. A new reminder time also arms or cancels the daily notification, so
 * the alarm always matches what is stored.
 */
class SetPreferenceAction(
    private val profile: ProfileWriter,
    private val themes: ThemePreference,
    private val reminders: ReminderScheduler,
    private val afterLog: AfterLogPreferences,
    private val chat: ChatPreferences,
    private val consent: CloudConsent? = null,
) : Action<Preference, Unit> {
    override val spec = spec(NAME, ActionKind.WRITE)

    override suspend fun run(
        input: Preference,
        ctx: ActionContext,
    ): PennyResult<Unit> =
        when (input) {
            is Preference.Theme -> PennyResult.Ok(themes.set(input.id))
            is Preference.AfterLog -> PennyResult.Ok(afterLog.set(input.prefs))
            is Preference.ChatLook -> PennyResult.Ok(chat.set(input.background))
            is Preference.QuestionLog -> consent?.let { PennyResult.Ok(it.setQuestionLog(input.on)) }
                ?: PennyResult.Err(PennyError.Unexpected("no_consent_store"))
            is ProfilePreference ->
                profile.setPreference(input).also { result ->
                    if (input is Preference.ReminderAt && result is PennyResult.Ok) reminders.schedule(input.time)
                }
        }

    companion object {
        val NAME = ActionName("set_preference")
    }
}

/** `change_salary_date`: 1-28 or the last day (`PeriodPlanner.LAST_DAY`). Input: the day. */
class ChangeSalaryDateAction(private val salary: SalaryDateChanger) : Action<Int, Unit> {
    override val spec = spec(NAME, ActionKind.WRITE)

    override suspend fun run(
        input: Int,
        ctx: ActionContext,
    ): PennyResult<Unit> = salary.changeSalaryDate(input)

    companion object {
        val NAME = ActionName("change_salary_date")
    }
}

/** `export_data` (READ): writes every row to a file the user shares. The file holds everything, so it is CORE. */
class ExportDataAction(private val exporter: DataExporter) : Action<ExportFormat, File> {
    override val spec = spec(NAME, ActionKind.READ, listOf(OutputField("file", Sensitivity.CORE)))

    override suspend fun run(
        input: ExportFormat,
        ctx: ActionContext,
    ): PennyResult<File> = exporter.export(input)

    companion object {
        val NAME = ActionName("export_data")
    }
}

/** `delete_all_data` (DESTRUCTIVE, S-G-10): the typed "DELETE" sheet is the confirmation. Input: also delete Drive backups. */
class DeleteAllDataAction(private val eraser: DataEraser) : Action<Boolean, Unit> {
    override val spec = spec(NAME, ActionKind.DESTRUCTIVE)

    override suspend fun run(
        input: Boolean,
        ctx: ActionContext,
    ): PennyResult<Unit> = eraser.eraseAll(input)

    companion object {
        val NAME = ActionName("delete_all_data")
    }
}
