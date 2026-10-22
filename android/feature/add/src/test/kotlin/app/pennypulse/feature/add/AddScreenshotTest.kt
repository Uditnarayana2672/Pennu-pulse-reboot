package app.pennypulse.feature.add

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.data.accounts.AccountWithBalance
import app.pennypulse.core.database.entity.AccountEntity
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.budget.Why
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class AddScreenshotTest {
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

    // Comp fixtures only: production accounts are never seeded.
    private val hdfc = account("hdfc", "HDFC", "tabler:building-bank", 1_240_000)
    private val cash = account("cash", "Cash", "tabler:cash", 50_000, "cash")
    private val accounts = listOf(
        hdfc,
        cash,
        account("icici", "ICICI", "tabler:building-bank", 386_000),
        account("upi", "UPI wallet", "tabler:device-mobile", 92_500, "wallet"),
    )
    private val expense = DevData.expenseCategories.map { it.category }
    private val income = DevData.incomeCategories.map { it.category }
    private fun cat(key: String): Category = (expense + income).first { it.templateKey == key }
    private val today = LocalDate.parse("2026-08-11")

    private fun base(mode: AddMode = AddMode.EXPENSE, expression: String = "", category: Category? = null) = AddUiState(
        mode = mode, expression = expression, amount = Money(expression.toLongOrNull()?.times(100) ?: 0).takeIf { it.minor > 0 },
        grid = AddRules.entryGrid((if (mode == AddMode.INCOME) DevData.incomeCategories else DevData.expenseCategories)),
        picker = AddRules.picker(if (mode == AddMode.INCOME) DevData.incomeCategories else DevData.expenseCategories),
        category = category, accounts = accounts, account = hdfc, from = hdfc, to = cash, date = today, today = today, timeLabel = "6:10 pm",
        effectiveBucket = category?.bucket,
        showWhy = category?.bucket == Bucket.WANTS,
    ).let {
        it.copy(save = AddRules.saveState(mode, it.amount, category != null, hdfc.account.id, cash.account.id))
    }

    private fun shoot(name: String, state: AddUiState) {
        rule.setContent { PhoneFrame { AddContent(state, AddActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun add() = shoot("add", base())

    @Test fun addFilled() = shoot("add-filled", base(expression = "260", category = cat("food")))

    @Test fun addIncome() = shoot("add-income", base(AddMode.INCOME))

    @Test fun addTransfer() = shoot("add-transfer", base(AddMode.TRANSFER, "5000"))

    @Test fun addDetails() = shoot(
        "add-details",
        base(expression = "260", category = cat("food")).copy(detailsOpen = true, merchant = "Chai Point", why = Why.IMPULSE),
    )

    @Test fun sheetCategories() = shoot("sheet-catpick", base().copy(sheet = AddSheet.Categories))

    @Test fun sheetAccount() = shoot("sheet-acct", base(category = cat("food")).copy(sheet = AddSheet.AccountPaid))

    @Test fun sheetAccountTransfer() = shoot("sheet-acct-from", base(AddMode.TRANSFER, "5000").copy(sheet = AddSheet.AccountFrom))

    @Test fun addDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("add-daylight", base()) }

    @Test fun addParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("add-parchment", base()) }

    @Test fun addRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("add-royal", base()) }
}
