package app.pennypulse.core.data

import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P18: debts added at onboarding are written with their category, in the one onboarding transaction. */
@RunWith(RobolectricTestRunner::class)
class OnboardingDebtRepositoryTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")

    @Before fun open() {
        db = newDb()
    }

    @After fun close() = db.close()

    @Test fun anEmiAddedAtOnboardingBecomesADebtCategoryWithItsScheduleAndFirstPeriodLimit() = runUnit {
        val repo = RoomOnboardingRepository(db, clock)
        val templates = repo.templates()
        val key = CategoryTemplate.CUSTOM_PREFIX + "bike"
        val debt = OnboardingRules.customTemplate(key, "Bike loan", Bucket.DEBT, 1000)
        val draft = OnboardingDraft(
            Money(2_625_000),
            28,
            setOf("food", "groceries", key),
            custom = listOf(debt),
            debts = mapOf(key to DebtInput(DebtType.EMI, emiAmount = Money.rupees(4_200), lastDueMonth = YearMonth.of(2028, 3), dueDay = 5)),
        )
        val plan = OnboardingPlanner(clock, SeqIds("p")).plan(draft, templates)
        repo.create(plan)

        val category = db.categoryDao().allLive().first { it.name == "Bike loan" }
        assertEquals("DEBT", category.defaultBucket)
        assertEquals(1, category.flexibility)
        val detail = assertNotNull(db.debtDao().find(category.id))
        assertEquals(420_000L, detail.emiAmountMinor)
        assertEquals("2028-03", detail.lastDueMonth)
        val limit = assertNotNull(db.budgetLimitDao().forPeriod(plan.period.id).firstOrNull { it.categoryId == category.id })
        assertEquals(420_000L, limit.limitMinor, "Aug 5 falls in the first period (28 Jul to 27 Aug)")
        assertEquals(1, limit.flexibilityOverride)
        assertEquals(10, plan.percentages.debt, "a Debt category switches to the 40/30/20/10 split")
    }

    @Test fun step3AsksNoAmountForADebt_andTheLimitComesFromTheSchedule() = runUnit {
        val key = CategoryTemplate.CUSTOM_PREFIX + "bike"
        val debt = OnboardingRules.customTemplate(key, "Bike loan", Bucket.DEBT, 1000)
        val draft = OnboardingDraft(
            Money(2_625_000),
            28,
            setOf("food", key),
            custom = listOf(debt),
            debts = mapOf(key to DebtInput(DebtType.EMI, emiAmount = Money.rupees(4_200), lastDueMonth = YearMonth.of(2028, 3))),
        )
        val templates = RoomOnboardingRepository(db, clock).templates()
        assertTrue(OnboardingRules.preview(draft, templates).rows.none { it.key == key })
        assertTrue(OnboardingRules.suggested(draft, templates).rows.none { it.key == key })
    }
}
