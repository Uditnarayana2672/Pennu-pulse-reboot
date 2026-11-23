package app.pennypulse.feature.settings

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.QuoteMode
import app.pennypulse.domain.settings.Profile
import app.pennypulse.domain.settings.SettingsProblem
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.domain.voice.VoiceInstallState
import app.pennypulse.domain.voice.VoiceModelOffer
import app.pennypulse.domain.voice.VoiceModelView
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class SettingsUiTest {
    @get:Rule val rule = createComposeRule()
    private val profile = Profile(
        displayName = "Udit",
        monthlyIncomeMinor = 2_625_000,
        monthStartDay = 28,
        notifyTimeLocal = "21:30",
        implementationIntention = "After I lock my phone for the night, I log my spending.",
    )
    private fun screen(
        sheet: String? = null,
        theme: ThemeId = ThemeId.MIDNIGHT,
        afterLog: AfterLogPrefs = AfterLogPrefs(),
        onAfterLog: (AfterLogPrefs) -> Unit = {},
        penny: PennyAi = PennyAi(),
        devTools: SettingsDevTools? = null,
    ) {
        rule.setContent {
            PhoneFrame {
                SettingsScreen(
                    profile, {}, {}, {}, {}, {}, onUpdate = {}, onSalaryDay = {}, onExport = {}, onDelete = { _, _ -> },
                    counts = { DataCounts(12, 16, 2, 12) }, theme = theme, initialSheet = sheet, afterLog = afterLog, onAfterLog = onAfterLog,
                    penny = penny, devTools = devTools,
                )
            }
        }
    }

    /** S4-C8: Settings gains ONE group, "After you log", with exactly three rows. Scrolled into view for the screenshot. */
    @Test fun afterYouLogGroup() {
        screen(afterLog = AfterLogPrefs(quotes = QuoteMode.ENCOURAGING_ONLY))
        rule.onNodeWithText("Insights").performScrollTo()
        rule.onNodeWithText("After you log", ignoreCase = true).assertIsDisplayed()
        rule.onNodeWithText("Check unusual amounts").assertExists()
        rule.onNodeWithText("Quotes").assertExists()
        rule.onNodeWithText("Encouraging only").assertExists()
        rule.onNodeWithText("Insights").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/settings-after-log.png")
    }

    @Test fun theQuotesPickerOffersOnEncouragingOnlyAndOff() {
        screen(sheet = "quotes")
        // The row behind the dialog shows the current value too, so a label can appear twice.
        listOf("On", "Encouraging only", "Off").forEach { assertTrue(it, rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty()) }
        rule.onRoot().captureRoboImage("src/test/screenshots/dialog-quotes.png")
    }

    @Test fun theSwitchesAndThePickerReportEachChange() {
        val changes = mutableListOf<AfterLogPrefs>()
        screen(afterLog = AfterLogPrefs(), onAfterLog = { changes += it })
        rule.onNodeWithContentDescription("Check unusual amounts").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Insights").performScrollTo().performClick()
        rule.onNodeWithText("Quotes").performScrollTo().performClick()
        rule.onNodeWithText("Off").performClick()
        assertEquals(
            listOf(
                AfterLogPrefs(checkUnusualAmounts = false),
                AfterLogPrefs(insights = false),
                AfterLogPrefs(quotes = QuoteMode.OFF),
            ),
            changes,
        )
        rule.onNodeWithText("Encouraging only").assertDoesNotExist() // the picker closed after the pick
    }

    private val learned = listOf(LearnedRow("1", "rapido", "Transport"), LearnedRow("2", "chai", "Food"))

    private val voiceBase = VoiceModelView(VoiceModelOffer.DOWNLOAD, VoiceInstallState.NOT_INSTALLED)

    /** P14 E1: the comp's Voice logging row, with its four values; hidden when the gate says Hidden. Open-source licences is in the first group. */
    @Test fun voiceLoggingRowShowsEachState() {
        var opened = 0
        screen(penny = PennyAi(voice = voiceBase, onVoiceModel = { opened++ }))
        rule.onNodeWithText("Voice logging").performScrollTo()
        rule.onNodeWithText("Download to turn on").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/settings-voice-logging.png")
        rule.onNodeWithText("Voice logging").performClick()
        assertEquals(1, opened)
    }

    private fun voiceValue(view: VoiceModelView, text: String) {
        screen(penny = PennyAi(voice = view))
        rule.onNodeWithText("Voice logging").performScrollTo()
        rule.onNodeWithText(text).assertExists()
    }

    @Test fun voiceValueWhenInstalled() = voiceValue(voiceBase.copy(install = VoiceInstallState.READY), "On this phone")

    @Test fun voiceValueWhileDownloading() = voiceValue(voiceBase.copy(install = VoiceInstallState.DOWNLOADING), "Downloading…")

    @Test fun voiceValueWhenThePhoneCannotRunIt() = voiceValue(voiceBase.copy(offer = VoiceModelOffer.UNSUPPORTED), "Not available · type instead")

    @Test fun noVoiceRowWhenHidden() {
        screen(penny = PennyAi(voice = voiceBase.copy(offer = VoiceModelOffer.HIDDEN)))
        rule.onNodeWithText("Voice logging").assertDoesNotExist()
    }

    @Test fun noVoiceRowWhileNotLoaded() {
        screen(penny = PennyAi(voice = null))
        rule.onNodeWithText("Voice logging").assertDoesNotExist()
    }

    @Test fun theLicencesRowOpensTheLicencesScreen() {
        var opened = 0
        rule.setContent {
            PhoneFrame {
                SettingsScreen(profile, {
                }, {
                }, {
                }, {
                }, {
                }, onUpdate = {
                }, onSalaryDay = {
                }, onExport = {}, onDelete = { _, _ -> }, counts = { DataCounts(0, 0, 0, 0) }, onLicences = { opened++ })
            }
        }
        rule.onNodeWithText("Open-source licences").performClick()
        assertEquals(1, opened)
    }

    @Test fun licencesListsThreeLicences() {
        rule.setContent { PhoneFrame { LicencesScreen {} } }
        rule.onNodeWithText("sherpa-onnx · Apache-2.0").assertExists()
        rule.onNodeWithText("Whisper model · MIT").assertExists()
        rule.onNodeWithText("Silero VAD · MIT").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/licences.png")
    }

    /** Step 5: Settings → Penny AI (chat background, what Penny learned, delete chats) and, in test builds only, Internal testing. */
    @Test fun pennyAiGroup() {
        screen(penny = PennyAi(learned = learned), devTools = SettingsDevTools({}, {}))
        rule.onNodeWithText("Try a chat answer").performScrollTo()
        rule.onNodeWithText("Chat background").assertExists()
        rule.onNodeWithText("See-through").assertExists()
        rule.onNodeWithText("2 words").assertExists()
        rule.onNodeWithText("Delete all chats now").assertExists()
        rule.onRoot().captureRoboImage("src/test/screenshots/settings-penny-ai.png")
    }

    @Test fun internalTestingIsHiddenWithoutDevTools() {
        screen()
        rule.onNodeWithText("Internal testing", ignoreCase = true).assertDoesNotExist()
    }

    @Test fun theLastCrashCanBeCopiedAndCleared() {
        val taps = mutableListOf<String>()
        val trace = "Penny Pulse 0.1 (debug)\njava.lang.ExceptionInInitializerError"
        screen(devTools = SettingsDevTools({}, {}, lastCrash = trace, onCopyCrash = { taps += "copy" }, onClearCrash = { taps += "clear" }))
        rule.onNodeWithText("Copy").performScrollTo().performClick()
        rule.onNodeWithText("Clear").performClick()
        rule.onNodeWithText("Last crash").assertExists()
        assertEquals(listOf("copy", "clear"), taps)
    }

    @Test fun theChatBackgroundPickerReportsTheChoice() {
        val picked = mutableListOf<ChatBackground>()
        screen(sheet = SHEET_CHAT_BACKGROUND, penny = PennyAi(onBackground = { picked += it }))
        rule.onRoot().captureRoboImage("src/test/screenshots/dialog-chat-background.png")
        rule.onNodeWithText("Solid").performClick()
        assertEquals(listOf(ChatBackground.SOLID), picked)
    }

    @Test fun learnedWordsCanBeForgottenOneByOne() {
        val forgotten = mutableListOf<String>()
        screen(sheet = SHEET_LEARNED, penny = PennyAi(learned = learned, onForget = { forgotten += it }))
        rule.onRoot().captureRoboImage("src/test/screenshots/dialog-learned.png")
        rule.onNodeWithContentDescription("Forget rapido").performClick()
        assertEquals(listOf("1"), forgotten)
    }

    @Test fun settings() {
        screen()
        rule.onRoot().captureRoboImage("src/test/screenshots/settings.png")
    }

    /** P8 part H: Lilac on the whole page, and the Appearance grid with its fifth card selected. */
    @Test fun settingsLilac() =
        PreviewTheme.with(ThemeId.LILAC) {
            screen(theme = ThemeId.LILAC)
            rule.onRoot().captureRoboImage("src/test/screenshots/settings-lilac.png")
        }

    @Test fun salaryDateSheet() {
        screen("salary")
        rule.onRoot().captureRoboImage("src/test/screenshots/sheet-msd.png")
    }

    @Test fun deleteSheet() {
        rule.setContent { PhoneFrame { DeleteDataSheet(DataCounts(12, 16, 2, 12), "", {}, false, {}, false, null, {}, {}) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/sheet-del.png")
    }

    @Test fun salaryPickerOffersDaysOneThroughTwentyEightAndTheLastDay() {
        var picked = 0
        rule.setContent { PhoneFrame { SalaryDateSheet(1, onDismiss = {}, onSelect = { picked = it }) } }
        rule.onNodeWithContentDescription("Day 1 of the month").assertExists()
        rule.onNodeWithContentDescription("Day 28 of the month").assertExists()
        rule.onNodeWithContentDescription("Day 29 of the month").assertDoesNotExist()
        rule.onNodeWithText("Last day of the month").performClick()
        assertEquals(PeriodPlanner.LAST_DAY, picked)
    }

    @Test fun destructiveActionRequiresExactConfirmationAndDisablesWhileBusy() {
        var deletes = 0
        rule.setContent { PhoneFrame { DeleteDataSheet(DataCounts(0, 0, 0, 0), "delete", {}, false, {}, false, null, { deletes++ }, {}) } }
        rule.onNodeWithText("Confirm delete").assertIsNotEnabled()
        assertEquals(0, deletes)
    }

    @Test fun deleteConfirmationAllowsTheExplicitActionOnlyAfterTypingDelete() {
        var deletes = 0
        rule.setContent { PhoneFrame { DeleteDataSheet(DataCounts(1, 2, 3, 4), "DELETE", {}, false, {}, false, null, { deletes++ }, {}) } }
        rule.onNodeWithText("Confirm delete").performClick()
        assertEquals(1, deletes)
    }

    @Test fun settingsOmitsSignOutAndOperationalFeatureFlags() {
        screen()
        rule.onNodeWithText("Sign out").assertDoesNotExist()
        rule.onNodeWithText("Feature flags").assertDoesNotExist()
    }

    /** S1-C1: a refused settings write says what it said before; anything unexpected says the old "Could not save". */
    @Test fun aRefusedWriteShowsTodaysWords() {
        val res = ApplicationProvider.getApplicationContext<Context>().resources
        fun text(problem: SettingsProblem) = settingsErrorText(PennyError.Validation(mapOf(SettingsProblem.FIELD to problem.key)), res)
        assertEquals("Set both quiet-hour times or clear both", text(SettingsProblem.QUIET_HOURS_PAIR))
        assertEquals("Salary date must be 1–28 or the last day of the month", text(SettingsProblem.SALARY_DAY_INVALID))
        assertEquals("Type DELETE to confirm", text(SettingsProblem.TYPE_DELETE))
        assertEquals(SettingsProblem.entries.size, SettingsProblem.entries.map(::text).toSet().size)
        assertEquals("Could not save", settingsErrorText(PennyError.Unexpected("IOException"), res))
    }
}
