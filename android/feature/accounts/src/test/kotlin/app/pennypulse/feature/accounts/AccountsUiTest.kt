package app.pennypulse.feature.accounts

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.pennypulse.core.ui.preview.PhoneFrame
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class AccountsUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun blockedDeleteKeepsErrorAndOffersArchive() {
        var archives = 0
        rule.setContent {
            PhoneFrame {
                AccountsContent(
                    AccountsUiState(form = AccountForm(id = "a", error = "12 transactions still point at it")),
                    AccountsActions(archive = {
                        archives++
                    }),
                )
            }
        }
        rule.onNodeWithText("12 transactions still point at it").assertIsDisplayed()
        rule.onNodeWithText("Archive").performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
        rule.runOnIdle { assertEquals(1, archives) }
    }

    @Test fun archivedAccountOffersRestoreAndBusyDisablesSave() {
        rule.setContent {
            PhoneFrame {
                AccountsContent(
                    AccountsUiState(form = AccountForm(id = "a", archived = true), busy = true),
                    AccountsActions(),
                )
            }
        }
        rule.onNodeWithText("Restore").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        rule.onNodeWithText("Saving…").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
    }
}
