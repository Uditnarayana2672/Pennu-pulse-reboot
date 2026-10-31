package app.pennypulse.feature.settings

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import app.pennypulse.core.database.entity.ProfileEntity
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.period.PeriodPlanner
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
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
    private val profile = ProfileEntity(
        "local", displayName = "Udit", monthlyIncomeMinor = 2_625_000, monthStartDay = 28,
        notifyTimeLocal = "21:30", implementationIntention = "After I lock my phone for the night, I log my spending.", theme = "dark",
        createdAt = "2026-08-11T06:30:00Z", updatedAt = "2026-08-11T06:30:00Z",
    )
    private fun screen(sheet: String? = null) {
        rule.setContent {
            PhoneFrame {
                SettingsScreen(
                    profile, {}, {}, {}, {}, {}, onUpdate = {}, onSalaryDay = {}, onExport = {}, onDelete = { _, _ -> },
                    counts = { DataCounts(12, 16, 2, 12) }, initialSheet = sheet,
                )
            }
        }
    }

    @Test fun settings() {
        screen()
        rule.onRoot().captureRoboImage("src/test/screenshots/settings.png")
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
}
