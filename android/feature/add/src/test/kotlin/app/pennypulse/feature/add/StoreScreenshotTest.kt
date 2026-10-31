package app.pennypulse.feature.add

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Play Store capture: AddScreenshotTest's "add-filled" fixture at 3x (1170x2532). Written to build/store, never to the goldens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class StoreScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun account(id: String, name: String, icon: String, balance: Long, type: String = "bank") = AccountWithBalance(
        AccountEntity(
            id = id,
            userId = "local",
            name = name,
            nameNormalized = name.lowercase(),
            type = type,
            icon = icon,
            createdAt = "2026-08-11T00:00:00Z",
            updatedAt = "2026-08-11T00:00:00Z",
        ),
        balance,
        0,
    )

    @Test fun addFilled() {
        val hdfc = account("hdfc", "HDFC", "tabler:building-bank", 1_240_000)
        val cash = account("cash", "Cash", "tabler:cash", 50_000, "cash")
        val accounts = listOf(
            hdfc,
            cash,
            account("icici", "ICICI", "tabler:building-bank", 386_000),
            account("upi", "UPI wallet", "tabler:device-mobile", 92_500, "wallet"),
        )
        val food = DevData.expenseCategories.map { it.category }.first { it.templateKey == "food" }
        val today = LocalDate.parse("2026-08-11")
        val amount = Money(26_000)
        val state = AddUiState(
            mode = AddMode.EXPENSE, expression = "260", amount = amount,
            grid = AddRules.entryGrid(DevData.expenseCategories), picker = AddRules.picker(DevData.expenseCategories),
            category = food, accounts = accounts, account = hdfc, from = hdfc, to = cash, date = today, today = today, timeLabel = "6:10 pm",
            effectiveBucket = food.bucket, showWhy = food.bucket == Bucket.WANTS,
            save = AddRules.saveState(AddMode.EXPENSE, amount, true, hdfc.account.id, cash.account.id),
        )
        rule.setContent { PhoneFrame { AddContent(state, AddActions()) } }
        rule.onRoot().captureRoboImage("build/store/add.png")
    }
}
