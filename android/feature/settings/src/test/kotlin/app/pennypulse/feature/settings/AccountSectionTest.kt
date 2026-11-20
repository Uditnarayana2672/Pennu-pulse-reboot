package app.pennypulse.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Settings → Account (S6 F3): every state, in all five themes, plus what each row does. Invented test values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h700dp-xhdpi")
class AccountSectionTest {
    @get:Rule val rule = createComposeRule()

    private val signedOut = AccountUi()
    private val free = AccountUi(signedIn = true, supportId = "a1b2c3d4", planKey = "free", plansAvailable = true)
    private val pro = free.copy(planKey = "pro", hasPaidPlan = true, renewsOn = LocalDate.of(2026, 12, 20))

    private fun show(ui: AccountUi, actions: AccountActions = AccountActions()) {
        rule.setContent { PhoneFrame { Column(Modifier.padding(PennyTheme.spacing.s14)) { AccountSection(ui, actions) } } }
    }

    private fun shoot(name: String, ui: AccountUi = pro) {
        show(ui)
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun midnight() = shoot("account")

    @Test fun daylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("account-daylight") }

    @Test fun parchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("account-parchment") }

    @Test fun royal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("account-royal") }

    @Test fun lilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("account-lilac") }

    @Test fun signedOutShot() = shoot("account-signed-out", signedOut)

    @Test fun freeShot() = shoot("account-free", free)

    @Test fun confirmingDeleteShot() = shoot("account-delete", pro.copy(confirmingDelete = true))

    @Test fun signedOutOffersOnlySignInAndSaysWhenItIsNeeded() {
        var signedIn = 0
        show(signedOut, AccountActions(onSignIn = { signedIn++ }))
        rule.onNodeWithText("Not signed in. You only need to sign in for cloud questions, Drive backup and plans.").assertExists()
        rule.onNodeWithText("Sign in with Google").performClick()
        assertEquals(1, signedIn)
        rule.onNodeWithText("Sign out").assertDoesNotExist()
        rule.onNodeWithText("Delete account").assertDoesNotExist()
    }

    @Test fun signedInShowsSupportIdPlanAndRenewal() {
        show(pro)
        rule.onNodeWithText("Support ID: a1b2c3d4").assertExists()
        rule.onNodeWithText("Plan: Pro · renews on 20 Dec").assertExists()
        rule.onNodeWithText("Manage subscription").assertExists()
        rule.onNodeWithText("Plans").assertExists()
    }

    @Test fun aFreeUserHasNoManageSubscriptionAndNoPlansRowUntilPlansExist() {
        show(free.copy(plansAvailable = false))
        rule.onNodeWithText("Plan: Free").assertExists()
        rule.onNodeWithText("Manage subscription").assertDoesNotExist()
        rule.onNodeWithText("Plans").assertDoesNotExist()
    }

    @Test fun eachRowCallsItsAction() {
        val calls = mutableListOf<String>()
        show(
            pro,
            AccountActions(onSignOut = { calls += "out" }, onPlans = { calls += "plans" }, onManage = { calls += "manage" }, onAskDelete = { calls += "ask" }),
        )
        rule.onNodeWithText("Plans").performClick()
        rule.onNodeWithText("Manage subscription").performClick()
        rule.onNodeWithText("Sign out").performClick()
        rule.onNodeWithText("Delete account").performClick()
        assertEquals(listOf("plans", "manage", "out", "ask"), calls)
    }

    @Test fun deletingNamesWhatGoesAndWhatStaysAndNeedsAConfirmation() {
        var confirmed = 0
        var cancelled = 0
        show(pro.copy(confirmingDelete = true), AccountActions(onConfirmDelete = { confirmed++ }, onCancelDelete = { cancelled++ }))
        rule.onNodeWithText("Delete your account?").assertExists()
        rule.onNodeWithText(
            "Removes your sign-in record, purchases and usage from our server. Your data on this phone stays. Cancel any subscription in Google Play first.",
        ).assertExists()
        rule.onNodeWithText("Keep").performClick()
        rule.onNodeWithText("Delete").performClick()
        assertEquals(listOf(1, 1), listOf(cancelled, confirmed))
    }

    @Test fun everyRowIsAtLeast48dpTall() {
        show(pro)
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { assertTrue("row ${it.size}", it.size.height >= 96) }
        rule.onAllNodes(hasClickAction())[0].assertHeightIsAtLeast(48.dp)
    }
}
