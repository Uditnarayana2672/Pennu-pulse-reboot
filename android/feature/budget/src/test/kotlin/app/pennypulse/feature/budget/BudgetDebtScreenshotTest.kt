package app.pennypulse.feature.budget

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.preview.PhoneFrameOfHeight
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtRow
import app.pennypulse.domain.debt.DebtTag
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import java.time.LocalDate.parse
import java.time.YearMonth
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** P18: the Debt section and its sheet, every state Udit named, in all five themes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h1100dp-xhdpi")
class BudgetDebtScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, state: BudgetUiState, height: Dp = 1100.dp) {
        rule.setContent { PhoneFrameOfHeight(height) { BudgetContent(state, BudgetActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private fun row(id: String, name: String, tag: DebtTag, type: DebtType? = DebtType.EMI, block: (DebtRow) -> DebtRow = { it }) =
        block(DebtRow(id, name, "tabler:receipt", type, tag))

    private val debts = listOf(
        row("a", "Bike loan", DebtTag.DUE) {
            it.copy(due = Money.rupees(4_200), nextDue = parse("2026-08-20"), emisLeft = 14, lastMonth = YearMonth.of(2027, 9))
        },
        row("b", "Home loan", DebtTag.PART_PAID) {
            it.copy(due = Money.rupees(8_400), paid = Money.rupees(4_200), emisLeft = 14, lastMonth = YearMonth.of(2028, 3))
        },
        row("c", "Phone EMI", DebtTag.NOT_LOGGED) {
            it.copy(due = Money.rupees(2_100), nextDue = parse("2026-08-05"), emisLeft = 6, lastMonth = YearMonth.of(2027, 1))
        },
        row("d", "Car loan", DebtTag.PAID) { it.copy(due = Money.rupees(9_000), paid = Money.rupees(9_000), emisLeft = 14, lastMonth = YearMonth.of(2028, 3)) },
        row("e", "Hand loan", DebtTag.DUE, DebtType.BORROWED) { it.copy(remaining = Money.rupees(20_000), counterparty = "Asha", dueOn = parse("2026-08-25")) },
        row("f", "Late fee", DebtTag.OVERDUE, DebtType.ONE_TIME) { it.copy(remaining = Money.rupees(900), dueOn = parse("2026-08-05")) },
        row("g", "Cousin", DebtTag.NONE, DebtType.BORROWED) { it.copy(remaining = Money.rupees(12_000), counterparty = "Asha") },
        row("h", "Old loan", DebtTag.FINISHED) { it.copy(lastMonth = YearMonth.of(2026, 7)) },
        row("i", "Card EMI", DebtTag.ADD_DETAILS, null),
    )

    /** Two ordinary limits, so the Debt section is on the first screen. */
    private val shortBoard = BudgetFixtures.board().let { it.copy(model = it.model.copy(rows = it.model.rows.take(2)), debts = debts) }
    private val withDebts = BudgetUiState(board = shortBoard)
    private val sheet = withDebts.copy(
        debt = DebtForm(
            "a",
            "Bike loan",
            "tabler:receipt",
            DebtDraft(amount = "4200", emisLeft = "14", dueDay = "20"),
            lastEmi = YearMonth.of(2027, 9),
            today = LocalDate.parse("2026-08-11"),
        ),
    )

    @Test fun debtSectionMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("budget-debt-midnight", withDebts) }

    @Test fun debtSectionDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("budget-debt-daylight", withDebts) }

    @Test fun debtSectionParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("budget-debt-parchment", withDebts) }

    @Test fun debtSectionRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("budget-debt-royal", withDebts) }

    @Test fun debtSectionLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("budget-debt-lilac", withDebts) }

    @Test fun debtSheetMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("sheet-debt-midnight", sheet) }

    @Test fun debtSheetDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("sheet-debt-daylight", sheet) }

    @Test fun debtSheetParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("sheet-debt-parchment", sheet) }

    @Test fun debtSheetRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("sheet-debt-royal", sheet) }

    @Test fun debtSheetLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("sheet-debt-lilac", sheet) }
}
