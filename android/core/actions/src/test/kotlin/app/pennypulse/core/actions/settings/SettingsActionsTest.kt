package app.pennypulse.core.actions.settings

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.port.DataEraser
import app.pennypulse.domain.port.DataExporter
import app.pennypulse.domain.port.ProfileWriter
import app.pennypulse.domain.port.SalaryDateChanger
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.reminder.ReminderScheduler
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.QuoteMode
import app.pennypulse.domain.settings.ExportFormat
import app.pennypulse.domain.settings.Preference
import app.pennypulse.domain.settings.ProfilePreference
import app.pennypulse.domain.theme.ThemeId
import java.io.File
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest

class SettingsActionsTest {
    private val calls = mutableListOf<String>()
    private val scheduled = mutableListOf<LocalTime?>()
    private var profileResult: PennyResult<Unit> = PennyResult.Ok(Unit)
    private val profile =
        object : ProfileWriter {
            override suspend fun setPreference(preference: ProfilePreference): PennyResult<Unit> {
                calls += "profile $preference"
                return profileResult
            }
        }
    private val themes =
        object : ThemePreference {
            override val theme = MutableStateFlow(ThemeId.MIDNIGHT)

            override suspend fun set(theme: ThemeId) {
                calls += "theme $theme"
            }
        }
    private val salary =
        object : SalaryDateChanger {
            override suspend fun changeSalaryDate(day: Int): PennyResult<Unit> = PennyResult.Ok(Unit).also { calls += "salary $day" }
        }
    private val exporter =
        object : DataExporter {
            override suspend fun export(format: ExportFormat): PennyResult<File> = PennyResult.Ok(File("export.$format")).also { calls += "export $format" }
        }
    private val eraser =
        object : DataEraser {
            override suspend fun counts() = DataCounts(1, 2, 3, 4)

            override suspend fun eraseAll(deleteDrive: Boolean): PennyResult<Unit> = PennyResult.Ok(Unit).also { calls += "erase $deleteDrive" }
        }

    private val afterLog =
        object : AfterLogPreferences {
            override val prefs = MutableStateFlow(AfterLogPrefs())

            override suspend fun set(prefs: AfterLogPrefs) {
                calls += "afterLog $prefs"
            }
        }

    private val chat =
        object : ChatPreferences {
            override val background = MutableStateFlow(ChatBackground.TRANSLUCENT)

            override suspend fun set(background: ChatBackground) {
                calls += "chat $background"
            }
        }

    private val consent =
        object : app.pennypulse.domain.ai.CloudConsent {
            override val noticeSeen = MutableStateFlow(true)
            override val questionLog = MutableStateFlow(true)

            override suspend fun accept(questionLog: Boolean) = Unit

            override suspend fun setQuestionLog(on: Boolean) {
                calls += "qlog $on"
                questionLog.value = on
            }
        }

    private val all =
        listOf(
            SetPreferenceAction(profile, themes, ReminderScheduler { scheduled += it }, afterLog, chat, consent),
            ChangeSalaryDateAction(salary),
            ExportDataAction(exporter),
            DeleteAllDataAction(eraser),
        )
    private val executor = ActionExecutor(SetActionCatalog(all.toSet()), PolicyEngine { GateDecision.Allowed }, NoReviewSink)

    @Test fun specsMatchTheApprovedTable() {
        assertEquals(
            mapOf(
                "set_preference" to ActionKind.WRITE,
                "change_salary_date" to ActionKind.WRITE,
                "export_data" to ActionKind.READ,
                "delete_all_data" to ActionKind.DESTRUCTIVE,
            ),
            all.associate { it.spec.name.value to it.spec.kind },
        )
        assertTrue(all.none { it.spec.lockSafe })
        assertEquals(Sensitivity.CORE, ExportDataAction(exporter).spec.outputFields.single().sensitivity, "an export holds everything")
    }

    @Test fun theThemeGoesToThePhoneAndProfileFieldsToTheProfile() =
        runTest {
            executor.run<Unit>(SetPreferenceAction.NAME, Preference.Theme(ThemeId.PARCHMENT))
            executor.run<Unit>(SetPreferenceAction.NAME, Preference.DisplayName("Asha"))
            assertEquals(listOf("theme PARCHMENT", "profile DisplayName(value=Asha)"), calls)
            assertTrue(scheduled.isEmpty())
        }

    @Test fun theAfterLogRowsGoToThePhoneNotTheProfile() =
        runTest {
            val prefs = AfterLogPrefs(checkUnusualAmounts = false, quotes = QuoteMode.ENCOURAGING_ONLY, insights = false)
            assertEquals(PennyResult.Ok(Unit), executor.run<Unit>(SetPreferenceAction.NAME, Preference.AfterLog(prefs)))
            assertEquals(listOf("afterLog $prefs"), calls)
        }

    @Test fun theChatBackgroundGoesToThePhone() =
        runTest {
            assertEquals(PennyResult.Ok(Unit), executor.run<Unit>(SetPreferenceAction.NAME, Preference.ChatLook(ChatBackground.SOLID)))
            assertEquals(listOf("chat SOLID"), calls)
        }

    /** P13 part H: Settings → Penny AI → question log, on this phone, through `set_preference` like the other phone settings. */
    @Test fun theQuestionLogSwitchGoesToThePhone() =
        runTest {
            assertEquals(PennyResult.Ok(Unit), executor.run<Unit>(SetPreferenceAction.NAME, Preference.QuestionLog(false)))
            assertEquals(listOf("qlog false"), calls)
            assertEquals(false, consent.questionLog.value)
        }

    @Test fun aSavedReminderArmsTheNotificationAndARefusedOneDoesNot() =
        runTest {
            executor.run<Unit>(SetPreferenceAction.NAME, Preference.ReminderAt(LocalTime.of(21, 30)))
            assertEquals(listOf<LocalTime?>(LocalTime.of(21, 30)), scheduled)
            profileResult = PennyResult.Err(PennyError.Unexpected("x"))
            executor.run<Unit>(SetPreferenceAction.NAME, Preference.ReminderAt(null))
            assertEquals(listOf<LocalTime?>(LocalTime.of(21, 30)), scheduled)
        }

    @Test fun salaryAndExportReachTheirPorts() =
        runTest {
            executor.run<Unit>(ChangeSalaryDateAction.NAME, 28)
            assertEquals(PennyResult.Ok(File("export.CSV")), executor.run<File>(ExportDataAction.NAME, ExportFormat.CSV))
            assertEquals(listOf("salary 28", "export CSV"), calls)
        }

    @Test fun deleteAllAsksFirstAndIsNeverOfferedToChatWithoutConfirmation() =
        runTest {
            assertIs<PennyError.NeedsConfirmation>((executor.run<Unit>(DeleteAllDataAction.NAME, true) as PennyResult.Err).error)
            assertIs<PennyError.NeedsConfirmation>(
                (executor.execute(DeleteAllDataAction.NAME, true, ActionContext(Channel.CHAT, locked = false)) as PennyResult.Err).error,
            )
            assertTrue(calls.isEmpty())
            executor.run<Unit>(DeleteAllDataAction.NAME, false, ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog))
            assertEquals(listOf("erase false"), calls)
        }
}
