package app.pennypulse.feature.add

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.components.EntryTimeSheet
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.accounts.Account
import app.pennypulse.domain.accounts.AccountWithBalance
import app.pennypulse.domain.behaviour.StoredTime
import app.pennypulse.domain.behaviour.TimeBasis
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.budget.AddRules
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.LocalTime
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
        Account(id = id, name = name, type = type, icon = icon, isArchived = false),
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
        category = category, accounts = accounts, account = hdfc, from = hdfc, to = cash, date = today, today = today, open = true,
    )

    private fun shoot(name: String, state: AddUiState) {
        rule.setContent { PhoneFrame { AddContent(state, AddActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun add() = shoot("add", base())

    @Test fun addFilled() = shoot("add-filled", base(expression = "260", category = cat("food")))

    @Test fun addIncome() = shoot("add-income", base(AddMode.INCOME))

    @Test fun addTransfer() = shoot("add-transfer", base(AddMode.TRANSFER, "5000"))

    /** P7: Edit is the same logger, prefilled, with a title in place of the tabs (target `logger-edit`). */
    private val edit get() = base(expression = "6000", category = cat("emi_loans")).copy(editing = true, date = today.minusDays(2), note = "Rent share")

    @Test fun loggerEdit() = shoot("logger-edit", edit)

    /** P17 part B: the edit screen's time line under the date (approved sketch, LLD 23 §4.1). */
    @Test fun loggerEditTime() = shoot("logger-edit-time", edit.copy(time = StoredTime(TimeBasis.LOGGING, LocalTime.of(13, 5), null)))

    @Test fun loggerEditTimeUnknownLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("logger-edit-time-unknown-lilac", edit.copy(time = StoredTime.UNKNOWN)) }

    /** The shared time sheet the line opens: the Settings reminder grid, Save and "Time unknown". */
    @Test fun entryTimeSheet() {
        rule.setContent { PhoneFrame { EntryTimeSheet(LocalTime.of(13, 5), {}, {}, {}) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/entry-time-sheet.png")
    }

    /** P7 targets `logger-add` (nothing picked), `logger-errors` (Save tapped with nothing filled) and `acct-picker`. */
    private val blank: AddUiState get() = base().copy(account = null, from = null, to = null)
    private val errors: AddUiState get() = blank.copy(errors = setOf(AddRules.Missing.AMOUNT, AddRules.Missing.CATEGORY, AddRules.Missing.ACCOUNT), shake = 0)
    private val picker: AddUiState get() = blank.copy(sheet = AddSheet.AccountPaid)

    /** P10 part D: the "Check before saving" dialog over the logger, a usual ₹240 lunch typed as ₹2,400. */
    private val check: AddUiState get() {
        val food = cat("food")
        return base(expression = "2400", category = food).copy(
            note = "lunch",
            check = MistakeDialog(
                amount = Money(240_000),
                category = food,
                fixAmount = Money(24_000),
                fixCategory = food,
                usual = Money(24_000),
                keyword = "lunch",
                patternKeys = listOf("B"),
            ),
        )
    }

    @Test fun checkDialog() = shoot("check-dialog", check)

    @Test fun checkDialogDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("check-dialog-daylight", check) }

    @Test fun checkDialogParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("check-dialog-parchment", check) }

    @Test fun checkDialogRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("check-dialog-royal", check) }

    @Test fun checkDialogLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("check-dialog-lilac", check) }

    @Test fun loggerAdd() = shoot("logger-add", blank)

    @Test fun loggerErrors() = shoot("logger-errors", errors)

    @Test fun accountPicker() = shoot("acct-picker", picker)

    @Test fun loggerAddDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("logger-add-daylight", blank) }

    @Test fun loggerAddParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("logger-add-parchment", blank) }

    @Test fun loggerAddRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("logger-add-royal", blank) }

    @Test fun loggerAddLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("logger-add-lilac", blank) }

    @Test fun loggerErrorsDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("logger-errors-daylight", errors) }

    @Test fun loggerErrorsParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("logger-errors-parchment", errors) }

    @Test fun loggerErrorsRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("logger-errors-royal", errors) }

    @Test fun loggerErrorsLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("logger-errors-lilac", errors) }

    @Test fun accountPickerDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("acct-picker-daylight", picker) }

    @Test fun accountPickerParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("acct-picker-parchment", picker) }

    @Test fun accountPickerRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("acct-picker-royal", picker) }

    @Test fun accountPickerLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("acct-picker-lilac", picker) }

    @Test fun loggerEditDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("logger-edit-daylight", edit) }

    @Test fun loggerEditParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("logger-edit-parchment", edit) }

    @Test fun loggerEditRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("logger-edit-royal", edit) }

    @Test fun loggerEditLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("logger-edit-lilac", edit) }

    @Test fun sheetCategories() = shoot("sheet-catpick", base().copy(sheet = AddSheet.Categories))

    @Test fun sheetAccount() = shoot("sheet-acct", base(category = cat("food")).copy(sheet = AddSheet.AccountPaid))

    @Test fun sheetAccountTransfer() = shoot("sheet-acct-from", base(AddMode.TRANSFER, "5000").copy(sheet = AddSheet.AccountFrom))

    @Test fun addDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("add-daylight", base()) }

    @Test fun addParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("add-parchment", base()) }

    @Test fun addRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("add-royal", base()) }

    @Test fun addLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("add-lilac", base()) }
}
