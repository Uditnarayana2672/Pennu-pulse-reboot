package app.pennypulse.feature.categories

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.DevIcons
import app.pennypulse.core.ui.preview.PhoneFrameOfHeight
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.debt.DebtDetail
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** P18: the type picker, the debt fields for each type, the card-bill hint, leaving Debt, and the list. All five themes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h1500dp-xhdpi")
class CategoriesDebtScreenshotTest {
    @get:Rule val rule = createComposeRule()

    /** The form scrolls, so its goldens use a frame tall enough to show every field, the hint and Save. */
    private fun shoot(name: String, state: CategoriesUiState, height: Dp = 1500.dp) {
        rule.setContent { PhoneFrameOfHeight(height) { CategoriesContent(state, CategoriesActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val today = LocalDate.parse("2026-08-11")
    private val list = CategoriesUiState(items = DevData.expenseCategories, loaded = true, iconChoices = DevIcons.choices, today = today)
    private fun newForm(draft: DebtDraft, name: String = "Bike loan") =
        CategoryForm(id = null, kind = CategoryKind.EXPENSE, name = name, bucket = Bucket.DEBT, debt = draft)

    private val emi = list.copy(form = newForm(DebtDraft(amount = "4200", emisLeft = "14", dueDay = "5")), lastEmi = YearMonth.of(2027, 9))
    private val borrowed = list.copy(form = newForm(DebtDraft(DebtType.BORROWED, amount = "20000", counterparty = "Asha"), "Hand loan"))
    private val oneTime = list.copy(form = newForm(DebtDraft(DebtType.ONE_TIME, amount = "9000", dueOn = LocalDate.parse("2027-01-15")), "Fine"))
    private val schedule = DebtSchedule(Clock.fixed(Instant.parse("2026-08-11T06:30:00Z"), ZoneId.of("Asia/Kolkata")))
    private val missing = list.copy(
        form = newForm(DebtDraft(), "Bike loan").copy(tried = true),
        debtProblems = DebtDraft().problems(schedule),
    )
    private val card = list.copy(
        form = newForm(DebtDraft(amount = "12000", emisLeft = "1"), "Credit card bill"),
        cardHint = true,
        lastEmi = YearMonth.of(2026, 8),
    )
    private val leaving = list.copy(
        form = CategoryForm("loan", CategoryKind.EXPENSE, "Bike loan", bucket = Bucket.WANTS, originalBucket = Bucket.DEBT, tried = true),
    )
    private val food = DevData.expenseCategories.first { it.category.templateKey == "food" }
    private val loan = food.copy(
        category = food.category.copy(id = "loan", name = "Bike loan", bucket = Bucket.DEBT, flexibility = 1, templateKey = null, pinned = false),
    )
    private val hand = loan.copy(category = loan.category.copy(id = "hand", name = "Hand loan"))
    private val bare = loan.copy(category = loan.category.copy(id = "bare", name = "Old card"))
    private val rows = list.copy(
        items = DevData.expenseCategories.take(2) + loan + hand + bare,
        debts = mapOf(
            "loan" to DebtDetail("loan", DebtType.EMI, today, emiAmount = Money.rupees(4_200), lastDueMonth = YearMonth.of(2027, 9)),
            "hand" to DebtDetail("hand", DebtType.BORROWED, today, totalOwed = Money.rupees(20_000), counterparty = "Asha"),
        ),
        emisLeft = mapOf("loan" to 14),
    )

    @Test fun emiMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("sheet-category-debt-emi-midnight", emi) }

    @Test fun emiDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("sheet-category-debt-emi-daylight", emi) }

    @Test fun emiParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("sheet-category-debt-emi-parchment", emi) }

    @Test fun emiRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("sheet-category-debt-emi-royal", emi) }

    @Test fun emiLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("sheet-category-debt-emi-lilac", emi) }

    @Test fun borrowedMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("sheet-category-debt-borrowed-midnight", borrowed) }

    @Test fun borrowedDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("sheet-category-debt-borrowed-daylight", borrowed) }

    @Test fun borrowedParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("sheet-category-debt-borrowed-parchment", borrowed) }

    @Test fun borrowedRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("sheet-category-debt-borrowed-royal", borrowed) }

    @Test fun borrowedLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("sheet-category-debt-borrowed-lilac", borrowed) }

    @Test fun oneTimeMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("sheet-category-debt-onetime-midnight", oneTime) }

    @Test fun oneTimeDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("sheet-category-debt-onetime-daylight", oneTime) }

    @Test fun oneTimeParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("sheet-category-debt-onetime-parchment", oneTime) }

    @Test fun oneTimeRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("sheet-category-debt-onetime-royal", oneTime) }

    @Test fun oneTimeLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("sheet-category-debt-onetime-lilac", oneTime) }

    @Test fun missingMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("sheet-category-debt-missing-midnight", missing) }

    @Test fun missingDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("sheet-category-debt-missing-daylight", missing) }

    @Test fun missingParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("sheet-category-debt-missing-parchment", missing) }

    @Test fun missingRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("sheet-category-debt-missing-royal", missing) }

    @Test fun missingLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("sheet-category-debt-missing-lilac", missing) }

    @Test fun cardMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("sheet-category-debt-card-midnight", card) }

    @Test fun cardDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("sheet-category-debt-card-daylight", card) }

    @Test fun cardParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("sheet-category-debt-card-parchment", card) }

    @Test fun cardRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("sheet-category-debt-card-royal", card) }

    @Test fun cardLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("sheet-category-debt-card-lilac", card) }

    @Test fun leavingMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("sheet-category-leaving-debt-midnight", leaving) }

    @Test fun leavingDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("sheet-category-leaving-debt-daylight", leaving) }

    @Test fun leavingParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("sheet-category-leaving-debt-parchment", leaving) }

    @Test fun leavingRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("sheet-category-leaving-debt-royal", leaving) }

    @Test fun leavingLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("sheet-category-leaving-debt-lilac", leaving) }

    @Test fun rowsMidnight() = PreviewTheme.with(ThemeId.MIDNIGHT) { shoot("categories-debt-rows-midnight", rows, 844.dp) }

    @Test fun rowsDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("categories-debt-rows-daylight", rows, 844.dp) }

    @Test fun rowsParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("categories-debt-rows-parchment", rows, 844.dp) }

    @Test fun rowsRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("categories-debt-rows-royal", rows, 844.dp) }

    @Test fun rowsLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("categories-debt-rows-lilac", rows, 844.dp) }
}
