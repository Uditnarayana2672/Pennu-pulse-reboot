package app.pennypulse.feature.accounts

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.DevIcons
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.accounts.Account
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class AccountsScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val account =
        Account(id = "hdfc", name = "HDFC", type = "bank", icon = "tabler:building-bank", isArchived = false)

    private val catalog = DevIcons.choices

    // Comp fixture only: production accounts are never seeded.
    private val state = AccountsUiState(
        items = listOf(
            AccountWithBalance(account, 1240000L, 12),
            AccountWithBalance(account.copy(id = "cash", name = "Cash", type = "cash", icon = "tabler:cash"), 50000L, 0),
            AccountWithBalance(account.copy(id = "icici", name = "ICICI"), 386000L, 3),
            AccountWithBalance(
                account.copy(id = "upi", name = "UPI wallet", type = "wallet", icon = "tabler:device-mobile"),
                92500L,
                0,
            ),
        ),
        choices = catalog,
        catalog = catalog,
    )

    private fun shoot(name: String, state: AccountsUiState) {
        rule.setContent { PhoneFrame { AccountsContent(state, AccountsActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun accounts() = shoot("accounts", state)

    @Test fun sheetAccount() = shoot(
        "sheet-account",
        state.copy(form = AccountForm(account.id, account.name, account.icon!!, account.type, "12400.00", 1240000L)),
    )

    @Test fun blockedDelete() = shoot(
        "sheet-account-blocked",
        state.copy(form = AccountForm(account.id, account.name, error = "12 transactions still point at it")),
    )

    /** "Delete this account?" over the edit dialog (Udit, 17 Nov 2026), the same card as the Records delete question. */
    @Test fun deleteConfirm() = shoot(
        "sheet-account-delete",
        state.copy(form = AccountForm(account.id, account.name, account.icon!!, account.type, "12400.00", 1240000L, confirmDelete = true)),
    )

    @Test fun accountsDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("accounts-daylight", state) }

    @Test fun accountsParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("accounts-parchment", state) }

    @Test fun accountsRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("accounts-royal", state) }

    @Test fun accountsLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("accounts-lilac", state) }
}
