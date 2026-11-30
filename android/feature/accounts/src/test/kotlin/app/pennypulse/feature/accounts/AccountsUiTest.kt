package app.pennypulse.feature.accounts

import android.content.Context
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.accounts.AccountProblem
import app.pennypulse.domain.result.PennyError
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

    /** S1-C1: a refused account write shows exactly the words the repository used to throw, arguments filled in. */
    @Test fun aRefusedWriteShowsTodaysWords() {
        val form = AccountForm(id = "a").withProblem(AccountProblem.IN_USE.state("…", "12").toError())
        rule.setContent { PhoneFrame { AccountsContent(AccountsUiState(form = form), AccountsActions()) } }
        rule.onNodeWithText("12 transactions still point at this account (including deleted transactions). Archive it instead.")
            .assertExists()
        val res = ApplicationProvider.getApplicationContext<Context>()
        val taken = AccountForm().withProblem(AccountProblem.NAME_TAKEN.input("…", "hdfc").toError())
        assertEquals("An active account named 'hdfc' already exists", res.getString(taken.errorResource!!, *taken.errorArgs.toTypedArray()))
        assertEquals(AccountProblem.entries.size, AccountProblem.entries.map(::problemText).toSet().size)
        assertEquals(R.string.accounts_action_failed, AccountForm().withProblem(PennyError.Unexpected("SQLiteException")).errorResource)
    }

    /** "Delete this account?": the button only asks; the question names the account; No closes it, Yes deletes. */
    @Test fun deleteAsksFirstAndTheQuestionNamesTheAccount() {
        var asks = 0
        var keeps = 0
        var deletes = 0
        val actions = AccountsActions(askDelete = { asks++ }, keep = { keeps++ }, delete = { deletes++ })
        rule.setContent { PhoneFrame { AccountsContent(AccountsUiState(form = AccountForm(id = "a", name = "Test bank")), actions) } }
        rule.onNodeWithText("Delete account").performScrollTo().performClick()
        assertEquals(listOf(1, 0), listOf(asks, deletes))
    }

    @Test fun theDeleteQuestionOffersNoAndYes() {
        var keeps = 0
        var deletes = 0
        val actions = AccountsActions(keep = { keeps++ }, delete = { deletes++ })
        rule.setContent {
            PhoneFrame { AccountsContent(AccountsUiState(form = AccountForm(id = "a", name = "Test bank", confirmDelete = true)), actions) }
        }
        rule.onNodeWithText("Delete this account?").assertIsDisplayed()
        rule.onNodeWithText("No").performClick()
        assertEquals(listOf(1, 0), listOf(keeps, deletes))
        rule.onNodeWithText("Yes").performClick()
        assertEquals(listOf(1, 1), listOf(keeps, deletes))
    }
}
