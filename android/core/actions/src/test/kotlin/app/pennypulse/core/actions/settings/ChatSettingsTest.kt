package app.pennypulse.core.actions.settings

import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.ProfileWriter
import app.pennypulse.domain.port.SalaryDateChanger
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.reminder.ReminderScheduler
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.QuoteMode
import app.pennypulse.domain.settings.Preference
import app.pennypulse.domain.settings.Profile
import app.pennypulse.domain.settings.ProfilePreference
import app.pennypulse.domain.theme.ThemeId
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest

/** P13 part G (LLD 21 §7.4): a setting by chat becomes the right action, is applied with Undo, and puts back exactly what was there. */
class ChatSettingsTest {
    private val log = mutableListOf<String>()
    private val profile = MutableStateFlow<Profile?>(Profile(notifyTimeLocal = "21:00", quietHoursStartLocal = "22:00", quietHoursEndLocal = "07:00"))
    private val themes = object : ThemePreference {
        override val theme = MutableStateFlow(ThemeId.MIDNIGHT)

        override suspend fun set(theme: ThemeId) {
            this.theme.value = theme
            log += "theme $theme"
        }
    }
    private val afterLog = object : AfterLogPreferences {
        override val prefs = MutableStateFlow(AfterLogPrefs())

        override suspend fun set(prefs: AfterLogPrefs) {
            this.prefs.value = prefs
            log += "afterLog $prefs"
        }
    }
    private val chat = object : ChatPreferences {
        override val background = MutableStateFlow(ChatBackground.TRANSLUCENT)

        override suspend fun set(background: ChatBackground) {
            this.background.value = background
            log += "chat $background"
        }
    }
    private val writer = object : ProfileWriter {
        override suspend fun setPreference(preference: ProfilePreference): PennyResult<Unit> {
            log += "profile $preference"
            profile.value = when (preference) {
                is Preference.ReminderAt -> profile.value?.copy(notifyTimeLocal = preference.time?.toString())
                is Preference.QuietHours -> profile.value?.copy(quietHoursStartLocal = preference.start, quietHoursEndLocal = preference.end)
                is Preference.MonthlyIncome -> profile.value?.copy(monthlyIncomeMinor = preference.minor)
                else -> profile.value
            }
            return PennyResult.Ok(Unit)
        }
    }
    private val salary = object : SalaryDateChanger {
        override suspend fun changeSalaryDate(day: Int): PennyResult<Unit> = PennyResult.Ok(Unit).also { log += "salary $day" }
    }
    private val reader = object : ProfileReader {
        override val profile = this@ChatSettingsTest.profile
    }
    private var gateOpen = true
    private val executor = ActionExecutor(
        SetActionCatalog(setOf(SetPreferenceAction(writer, themes, ReminderScheduler { log += "alarm $it" }, afterLog, chat), ChangeSalaryDateAction(salary))),
        PolicyEngine { if (gateOpen) GateDecision.Allowed else GateDecision.Locked },
        NoReviewSink,
    )
    private var n = 0
    private val settings = ChatSettings(executor, themes, afterLog, chat, reader) { "id-${n++}" }

    @Test fun everyKeyOfTheApplyClassBecomesTheOneRightWrite() = runTest {
        assertEquals(Preference.Theme(ThemeId.LILAC), settings.write("theme", "lilac")!!.input)
        assertEquals(Preference.AfterLog(AfterLogPrefs(quotes = QuoteMode.OFF)), settings.write("quotes", "off")!!.input)
        assertEquals(Preference.AfterLog(AfterLogPrefs(quotes = QuoteMode.ENCOURAGING_ONLY)), settings.write("quotes", "encouraging")!!.input)
        assertEquals(Preference.AfterLog(AfterLogPrefs(insights = false)), settings.write("insights", "off")!!.input)
        assertEquals(Preference.AfterLog(AfterLogPrefs(checkUnusualAmounts = false)), settings.write("mistake_check", "off")!!.input)
        assertEquals(Preference.ReminderAt(LocalTime.of(9, 0)), settings.write("reminder", "09:00")!!.input)
        assertEquals(Preference.ReminderAt(null), settings.write("reminder", "off")!!.input)
        assertEquals(Preference.QuietHours(null, null), settings.write("quiet_hours", "off")!!.input)
        assertEquals(Preference.ChatLook(ChatBackground.SOLID), settings.write("chat_background", "solid")!!.input)
        assertEquals(Preference.ChatLook(ChatBackground.TRANSLUCENT), settings.write("chat_background", "see_through")!!.input)
    }

    @Test fun theConfirmClassMapsToItsActionsAndNothingElseDoes() = runTest {
        assertEquals(Preference.MonthlyIncome(6_000_000), settings.write("monthly_income", "6000000")!!.input)
        assertEquals(ChangeSalaryDateAction.NAME, settings.write("salary_date", "5")!!.action)
        assertEquals(PeriodPlanner.LAST_DAY, settings.write("salary_date", "last")!!.input)
        for ((key, value) in listOf(
            "theme" to "neon", "quotes" to "maybe", "reminder" to "tea time", "salary_date" to "30", "monthly_income" to "-5",
            "monthly_income" to "x", "app_lock" to "off", "backup" to "now", "nope" to "on",
        )) {
            assertNull(settings.write(key, value), "$key=$value")
        }
        assertTrue(log.isEmpty(), "asking what a write would be never writes")
    }

    @Test fun applyingChangesTheSettingAtOnceAndUndoPutsBackExactlyWhatWasThere() = runTest {
        val applied = assertIs<PennyResult.Ok<AppliedChange>>(settings.applyWithUndo("theme", "lilac")).value
        assertEquals(ThemeId.LILAC, themes.theme.value)
        assertIs<PennyResult.Ok<Unit>>(settings.undo(applied.undoId))
        assertEquals(ThemeId.MIDNIGHT, themes.theme.value)

        val quotes = assertIs<PennyResult.Ok<AppliedChange>>(settings.applyWithUndo("quotes", "off")).value
        assertEquals(QuoteMode.OFF, afterLog.prefs.value.quotes)
        settings.undo(quotes.undoId)
        assertEquals(AfterLogPrefs(), afterLog.prefs.value)

        val reminder = assertIs<PennyResult.Ok<AppliedChange>>(settings.applyWithUndo("reminder", "off")).value
        assertNull(profile.value?.notifyTimeLocal)
        settings.undo(reminder.undoId)
        assertEquals("21:00", profile.value?.notifyTimeLocal, "the daily time is back, and so is its alarm")
        assertTrue("alarm 21:00" in log)

        val quiet = assertIs<PennyResult.Ok<AppliedChange>>(settings.applyWithUndo("quiet_hours", "off")).value
        settings.undo(quiet.undoId)
        assertEquals("22:00" to "07:00", profile.value?.quietHoursStartLocal to profile.value?.quietHoursEndLocal)
    }

    @Test fun undoingTwiceDoesNothingTheSecondTime() = runTest {
        val applied = assertIs<PennyResult.Ok<AppliedChange>>(settings.applyWithUndo("chat_background", "solid")).value
        settings.undo(applied.undoId)
        chat.background.value = ChatBackground.SOLID // the person changed it again by hand
        assertEquals(PennyResult.Err(PennyError.NotFound), settings.undo(applied.undoId))
        assertEquals(ChatBackground.SOLID, chat.background.value, "a stale undo must not overwrite a newer choice")
    }

    @Test fun theConfirmClassCannotBeAppliedAtOnceAndUnknownValuesWriteNothing() = runTest {
        assertIs<PennyResult.Err>(settings.applyWithUndo("monthly_income", "6000000"))
        assertIs<PennyResult.Err>(settings.applyWithUndo("salary_date", "5"))
        assertIs<PennyResult.Err>(settings.applyWithUndo("theme", "neon"))
        assertTrue(log.isEmpty(), "nothing was written: $log")
    }

    @Test fun aClosedGateStopsTheWriteAndKeepsNoUndo() = runTest {
        gateOpen = false
        assertIs<PennyResult.Err>(settings.applyWithUndo("theme", "lilac"))
        assertEquals(ThemeId.MIDNIGHT, themes.theme.value)
        assertEquals(PennyResult.Err(PennyError.NotFound), settings.undo("id-0"))
    }

    @Test fun aSavedConfirmCardRunsItsActionWithTheCardAsConfirmation() = runTest {
        val income = settings.write("monthly_income", "6000000")!!
        assertIs<PennyResult.Ok<Unit>>(settings.save(income, "card-1"))
        assertEquals(6_000_000L, profile.value?.monthlyIncomeMinor)
        assertIs<PennyResult.Ok<Unit>>(settings.save(settings.write("salary_date", "5")!!, "card-2"))
        assertTrue("salary 5" in log)
    }
}
