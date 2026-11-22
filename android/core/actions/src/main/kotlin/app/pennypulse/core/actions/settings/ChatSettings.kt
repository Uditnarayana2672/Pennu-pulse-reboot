package app.pennypulse.core.actions.settings

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.QuoteMode
import app.pennypulse.domain.settings.Preference
import app.pennypulse.domain.theme.ThemeId
import java.time.LocalTime
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.first

/** What one setting by chat becomes: the action and its input, from the ids of the settings list (LLD 21 §7.4). */
data class SettingWrite(val action: ActionName, val input: Any)

/** A change that was applied at once: [undoId] puts the setting back as it was. */
data class AppliedChange(val undoId: String)

/**
 * Settings by chat (P13 part G, LLD 21 §7.4). Two jobs:
 *  - [write] turns a (key, value) from the settings list into the one action that makes the change, so the confirm card and the
 *    apply-and-undo path use the same mapping;
 *  - [applyWithUndo] runs it at once for the settings that only make the app quieter or change its look, remembers the old value and
 *    can [undo] it.
 * Every write goes through the [ActionExecutor] with a proposal as the confirmation, so the gate and the action's own rules apply.
 */
class ChatSettings(
    private val executor: ActionExecutor,
    private val themes: ThemePreference,
    private val afterLog: AfterLogPreferences,
    private val chat: ChatPreferences,
    private val profile: ProfileReader,
    private val newId: () -> String,
) {
    private val before = ConcurrentHashMap<String, SettingWrite>()

    /** Null when the key or value is not one the app has. [value] is a value id, a time as `HH:mm`, or the amount in minor units. */
    suspend fun write(
        key: String,
        value: String,
    ): SettingWrite? =
        when (key) {
            "theme" -> ThemeId.entries.firstOrNull { it.key == value }?.let { SettingWrite(SetPreferenceAction.NAME, Preference.Theme(it)) }
            "quotes" -> quotes(value)?.let { m -> SettingWrite(SetPreferenceAction.NAME, Preference.AfterLog(afterLog.prefs.first().copy(quotes = m))) }
            "insights" -> onOff(value)?.let { SettingWrite(SetPreferenceAction.NAME, Preference.AfterLog(afterLog.prefs.first().copy(insights = it))) }
            "mistake_check" -> onOff(value)?.let {
                SettingWrite(SetPreferenceAction.NAME, Preference.AfterLog(afterLog.prefs.first().copy(checkUnusualAmounts = it)))
            }
            "reminder" -> reminder(value)
            "quiet_hours" -> if (value == OFF) SettingWrite(SetPreferenceAction.NAME, Preference.QuietHours(null, null)) else null
            "chat_background" -> background(value)?.let { SettingWrite(SetPreferenceAction.NAME, Preference.ChatLook(it)) }
            "monthly_income" -> value.toLongOrNull()?.takeIf { it > 0 }?.let { SettingWrite(SetPreferenceAction.NAME, Preference.MonthlyIncome(it)) }
            "salary_date" -> salaryDay(value)?.let { SettingWrite(ChangeSalaryDateAction.NAME, it) }
            else -> null
        }

    /** Applies at once and remembers how to put it back; the apply-and-undo class only (the confirm card never comes here). */
    suspend fun applyWithUndo(
        key: String,
        value: String,
    ): PennyResult<AppliedChange> {
        val change = write(key, value) ?: return PennyResult.Err(PennyError.Validation(mapOf("setting" to "unknown_setting")))
        val previous = current(key) ?: return PennyResult.Err(PennyError.Validation(mapOf("setting" to "cannot_undo")))
        val id = newId()
        val result = run(change, id)
        if (result is PennyResult.Err) return result
        before[id] = previous
        return PennyResult.Ok(AppliedChange(id))
    }

    /** Puts a setting back as it was before [applyWithUndo]. A second undo of the same change does nothing. */
    suspend fun undo(undoId: String): PennyResult<Unit> {
        val previous = before.remove(undoId) ?: return PennyResult.Err(PennyError.NotFound)
        val result = run(previous, newId())
        return if (result is PennyResult.Err) result else PennyResult.Ok(Unit)
    }

    /** Runs a confirmed [change] (a confirm card the user saved). [confirmedBy] is the proposal's id. */
    suspend fun save(
        change: SettingWrite,
        confirmedBy: String,
    ): PennyResult<Unit> {
        val result = run(change, confirmedBy)
        return if (result is PennyResult.Err) result else PennyResult.Ok(Unit)
    }

    private suspend fun run(
        change: SettingWrite,
        confirmedBy: String,
    ): PennyResult<Any?> = executor.execute(
        change.action,
        change.input,
        ActionContext(Channel.CHAT, locked = false, confirmedBy = Confirmation.Proposal(confirmedBy)),
    )

    /** The setting as it is now, as the write that restores it. */
    private suspend fun current(key: String): SettingWrite? =
        when (key) {
            "theme" -> SettingWrite(SetPreferenceAction.NAME, Preference.Theme(themes.theme.first()))
            "quotes", "insights", "mistake_check" -> SettingWrite(SetPreferenceAction.NAME, Preference.AfterLog(afterLog.prefs.first()))
            "chat_background" -> SettingWrite(SetPreferenceAction.NAME, Preference.ChatLook(chat.background.first()))
            "reminder" -> SettingWrite(SetPreferenceAction.NAME, Preference.ReminderAt(profile.profile.first()?.notifyTimeLocal?.let(::time)))
            "quiet_hours" -> profile.profile.first().let {
                SettingWrite(SetPreferenceAction.NAME, Preference.QuietHours(it?.quietHoursStartLocal, it?.quietHoursEndLocal))
            }
            else -> null
        }

    private fun quotes(v: String) =
        when (v) {
            "on" -> QuoteMode.ON
            "off" -> QuoteMode.OFF
            "encouraging" -> QuoteMode.ENCOURAGING_ONLY
            else -> null
        }

    private fun onOff(v: String) =
        when (v) {
            "on" -> true
            "off" -> false
            else -> null
        }

    private fun background(v: String) =
        when (v) {
            "solid" -> ChatBackground.SOLID
            "see_through" -> ChatBackground.TRANSLUCENT
            else -> null
        }

    private fun reminder(v: String): SettingWrite? =
        if (v ==
            OFF
        ) {
            SettingWrite(SetPreferenceAction.NAME, Preference.ReminderAt(null))
        } else {
            time(v)?.let { SettingWrite(SetPreferenceAction.NAME, Preference.ReminderAt(it)) }
        }

    private fun salaryDay(v: String): Int? = if (v == "last") PeriodPlanner.LAST_DAY else v.toIntOrNull()?.takeIf { it in 1..MAX_DAY }

    private fun time(text: String): LocalTime? = runCatching { LocalTime.parse(text) }.getOrNull()

    companion object {
        private const val OFF = "off"
        private const val MAX_DAY = 28
    }
}
