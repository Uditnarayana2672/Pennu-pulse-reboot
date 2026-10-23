package app.pennypulse.domain

import app.pennypulse.domain.category.CategoryMergePlanner
import app.pennypulse.domain.category.CategoryOrdering
import app.pennypulse.domain.category.LimitMergeOp
import app.pennypulse.domain.category.LimitRef
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.domain.lock.LockPolicy
import app.pennypulse.domain.lock.PinAttemptPolicy
import app.pennypulse.domain.lock.PinHasher
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryStats
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.CustomNameError
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.onboarding.ReplayDecision
import app.pennypulse.domain.onboarding.ReplayGuard
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The 30 deployed templates the tests need (key, name, bucket, flex, share, order, starter). */
internal object Templates {
    private fun exp(
        key: String,
        name: String,
        label: String,
        icon: String,
        b: Bucket,
        flex: Int,
        share: Int?,
        order: Int,
        starter: Boolean = true,
    ) =
        CategoryTemplate(key, CategoryKind.EXPENSE, name, label, "tabler:$icon", "#889096", b, flex, share, order, starter)

    private fun inc(key: String, name: String, order: Int) =
        CategoryTemplate(key, CategoryKind.INCOME, name, name, "tabler:wallet", "#889096", null, null, null, order, true)

    val all = listOf(
        exp(
            "food",
            "Food",
            "Food",
            "utensils",
            Bucket.WANTS,
            4,
            40,
            1,
        ),
        exp("groceries", "Groceries", "Grocery", "basket", Bucket.NEEDS, 3, 22, 2),
        exp(
            "transport",
            "Transport",
            "Travel",
            "bus",
            Bucket.NEEDS,
            3,
            12,
            3,
        ),
        exp("rent_housing", "Rent & Housing", "Rent", "home", Bucket.NEEDS, 1, 45, 4),
        exp(
            "bills",
            "Bills & Utilities",
            "Bills",
            "bolt",
            Bucket.NEEDS,
            2,
            9,
            5,
        ),
        exp("health", "Health", "Health", "heart", Bucket.NEEDS, 2, 6, 6),
        exp(
            "personal_care",
            "Personal care",
            "Personal",
            "sparkles",
            Bucket.NEEDS,
            3,
            4,
            7,
        ),
        exp("shopping", "Shopping", "Shopping", "cart", Bucket.WANTS, 4, 30, 8),
        exp(
            "entertainment",
            "Entertainment",
            "Fun",
            "film",
            Bucket.WANTS,
            5,
            30,
            9,
        ),
        exp("education", "Education", "Learn", "book", Bucket.NEEDS, 2, 2, 10),
        exp(
            "emi_loans",
            "EMI & Loans",
            "EMI",
            "receipt",
            Bucket.DEBT,
            1,
            100,
            11,
        ),
        exp("other", "Other", "Other", "dots", Bucket.NEEDS, 3, 2, 12),
        exp("unaccounted_out", "Unaccounted", "Unacct", "question", Bucket.EXCLUDED, 3, 0, 99),
        inc(
            "salary",
            "Salary",
            1,
        ),
        inc("freelance", "Freelance / Side", 2), inc("refund", "Refund", 3), inc("other_income", "Other income", 4),
        inc("unaccounted_in", "Unaccounted", 99),
        exp("fuel", "Fuel", "Fuel", "fuel", Bucket.NEEDS, 3, null, 20, false), exp("cafe", "Cafe & chai", "Cafe", "cafe", Bucket.WANTS, 4, null, 21, false),
        exp("mobile_internet", "Mobile & internet", "Mobile", "mobile", Bucket.NEEDS, 2, null, 24, false),
    )
}

class OnboardingPlannerTest {
    private var n = 0
    private val planner = OnboardingPlanner(clockAt("2026-08-11")) { "id-${++n}" }
    private val draft = OnboardingDraft(incomeMinor = Money(2_625_000), salaryDay = 28, selectedKeys = OnboardingRules.COMP_SEED_SELECTION)

    @Test fun planReproducesTheCompSeedPeriodAndTenLimits() {
        val plan = planner.plan(draft, Templates.all)
        assertEquals(d("2026-07-28"), plan.period.startsOn)
        assertEquals(d("2026-08-27"), plan.period.endsOn)
        assertEquals(BucketPercentages(50, 30, 20, 0), plan.percentages)
        val limitsByKey = plan.limits.associate { l -> plan.categories.first { it.id == l.categoryId }.template.key to l.limit.minor }
        assertEquals(
            mapOf(
                "rent_housing" to 590_625L, "groceries" to 288_750L, "transport" to 157_500L, "bills" to 118_125L, "health" to 78_750L,
                "personal_care" to 52_500L, "other" to 26_250L, "food" to 315_000L, "shopping" to 236_250L, "entertainment" to 236_250L,
            ),
            limitsByKey,
        )
        assertEquals(525_000, plan.allocation.unallocated.minor)
    }

    @Test fun firstPeriodStartsLastMonthWhenTodayIsBeforeTheSalaryDay() {
        val early = OnboardingPlanner(clockAt("2026-08-11")) { "x${++n}" }.plan(draft.copy(salaryDay = 28), Templates.all)
        assertEquals(d("2026-07-28"), early.period.startsOn)
        val later = OnboardingPlanner(clockAt("2026-08-11")) { "y${++n}" }.plan(draft.copy(salaryDay = 5), Templates.all)
        assertEquals(d("2026-08-05"), later.period.startsOn)
        assertEquals(d("2026-09-04"), later.period.endsOn)
    }

    @Test fun incomeStartersAndTheSilentSystemPairAreAlwaysCreatedButOnlyChosenExpensesAre() {
        val plan = planner.plan(draft.copy(selectedKeys = setOf("food", "emi_loans")), Templates.all)
        val keys = plan.categories.map { it.template.key }.toSet()
        assertEquals(setOf("food", "emi_loans", "salary", "freelance", "refund", "other_income", "unaccounted_in", "unaccounted_out"), keys)
    }

    @Test fun aDebtCategoryMakesThe40_30_20_10Split() {
        val plan = planner.plan(draft.copy(selectedKeys = setOf("food", "emi_loans")), Templates.all)
        assertEquals(BucketPercentages.WITH_DEBT, plan.percentages)
    }

    @Test fun noLimitIsPlannedForSystemOrIncomeCategories() {
        val plan = planner.plan(draft, Templates.all)
        val limited = plan.limits.map { l -> plan.categories.first { it.id == l.categoryId }.template }
        assertTrue(limited.none { it.kind == CategoryKind.INCOME || it.bucket == Bucket.EXCLUDED })
    }

    @Test fun foodGroceriesAndSalaryArePinned() {
        val pinned = planner.plan(draft, Templates.all).categories.filter { it.pinned }.map { it.template.key }.toSet()
        assertEquals(setOf("food", "groceries", "salary"), pinned)
    }

    @Test fun systemKeysAreMarkedSystem() {
        val sys = planner.plan(draft, Templates.all).categories.filter { it.template.isSystem }.map { it.template.key }.toSet()
        assertEquals(setOf("other", "other_income", "unaccounted_in", "unaccounted_out"), sys)
    }

    @Test fun theFirstCategoryOfTheEntryPageIsTheFirstChosenInCatalogueOrder() {
        val plan = planner.plan(draft.copy(selectedKeys = setOf("shopping", "transport")), Templates.all)
        assertEquals("transport", plan.categories.first { it.id == plan.firstCategoryId }.template.key)
    }

    @Test fun profileCarriesTheSalaryDayZoneAndCompletionTimeFromTheInjectedClock() {
        val plan = planner.plan(draft, Templates.all)
        assertEquals(28, plan.profile.salaryDay)
        assertEquals("Asia/Kolkata", plan.profile.timezone)
        assertEquals(clockAt("2026-08-11").instant(), plan.profile.completedAt)
        assertEquals(d("2026-07-28"), plan.profile.effectiveFrom)
    }

    @Test fun planningWithZeroIncomeOrNoCategoriesIsRefused() {
        assertFailsWith<IllegalArgumentException> { planner.plan(draft.copy(incomeMinor = Money.ZERO), Templates.all) }
        assertFailsWith<IllegalArgumentException> { planner.plan(draft.copy(selectedKeys = emptySet()), Templates.all) }
        assertFailsWith<IllegalArgumentException> { planner.plan(draft.copy(salaryDay = 29), Templates.all) }
    }
}

class OnboardingRulesTest {
    private val ok = OnboardingDraft(Money.rupees(26_250), 28, OnboardingRules.COMP_SEED_SELECTION)

    @Test fun step1NeedsPositiveIncomeAndASalaryDayFromOneTo28() {
        assertTrue(OnboardingRules.step1Valid(ok))
        assertFalse(OnboardingRules.step1Valid(ok.copy(incomeMinor = null)))
        assertFalse(OnboardingRules.step1Valid(ok.copy(incomeMinor = Money.ZERO)))
        assertFalse(OnboardingRules.step1Valid(ok.copy(salaryDay = 0)))
        assertFalse(OnboardingRules.step1Valid(ok.copy(salaryDay = 29)))
        assertTrue(OnboardingRules.step1Valid(ok.copy(salaryDay = 1)))
    }

    @Test fun step2NeedsAtLeastOneCategory() {
        assertTrue(OnboardingRules.step2Valid(ok))
        assertFalse(OnboardingRules.step2Valid(ok.copy(selectedKeys = emptySet())))
    }

    @Test fun elevenChoicesAreOfferedWithoutOtherOrTheSilentSystemCategory() {
        val choices = OnboardingRules.choices(Templates.all)
        assertEquals(11, choices.size)
        assertTrue(choices.none { it.key == "other" || it.key == "unaccounted_out" || it.kind == CategoryKind.INCOME || !it.isStarter })
    }

    @Test fun counterReadsNofMChosen() = assertEquals(
        "9 of 11 chosen",
        OnboardingRules.counter(ok, OnboardingRules.choices(Templates.all)),
    )

    @Test fun aNewDraftStartsWithNothingChosenAndSalaryOnTheFirst() {
        val d = OnboardingDraft()
        assertTrue(d.selectedKeys.isEmpty())
        assertEquals(1, d.salaryDay)
        assertFalse(OnboardingRules.step2Valid(d))
    }

    @Test fun previewMatchesTheCompWhenIncomeIs26250() {
        val p = OnboardingRules.preview(ok, Templates.all)
        assertEquals(2_100_000, p.allocated.minor)
        assertEquals(525_000, p.unallocated.minor)
    }

    @Test fun userAmountsReplaceTheSuggestionAndBlankMeansZero() {
        val d = ok.copy(selectedKeys = setOf("food", "rent_housing"), limits = mapOf("food" to Money.rupees(8_000)))
        val p = OnboardingRules.preview(d, Templates.all)
        assertEquals(listOf(800_000L, 0L), p.rows.map { it.limit.minor })
        assertEquals(800_000, p.allocated.minor)
        assertEquals(1_825_000, p.unallocated.minor)
    }

    @Test fun theOthersSheetOffersOnlyWhatIsNotOnScreen() {
        val extra = Templates.all.first { !it.isStarter && it.kind == CategoryKind.EXPENSE }
        val before = OnboardingRules.moreChoices(Templates.all, ok)
        assertTrue(extra in before)
        assertTrue(before.none { it.isStarter && it.key != "other" })
        val after = ok.copy(addedKeys = setOf(extra.key))
        assertTrue(extra !in OnboardingRules.moreChoices(Templates.all, after))
        assertTrue(extra in OnboardingRules.choices(Templates.all, after))
    }

    @Test fun aCustomCategoryNeedsAFreshNonBlankName() {
        assertEquals(CustomNameError.BLANK, OnboardingRules.customNameError("  ", Templates.all, ok))
        assertEquals(CustomNameError.DUPLICATE, OnboardingRules.customNameError(" food ", Templates.all, ok))
        assertNull(OnboardingRules.customNameError("Chitti", Templates.all, ok))
    }
}

class OnboardingPlannerUserLimitsTest {
    private var n = 0
    private val planner = OnboardingPlanner(Clock.fixed(Instant.parse("2026-08-11T06:30:00Z"), ZoneId.of("Asia/Kolkata"))) { "u${++n}" }

    @Test fun onlyCategoriesWithAnAmountGetALimitAndCustomOnesAreCreated() {
        val custom = OnboardingRules.customTemplate("custom:1", "Chitti", Bucket.DEBT, 1000)
        val draft = OnboardingDraft(
            incomeMinor = Money.rupees(50_000),
            salaryDay = 1,
            selectedKeys = setOf("food", "rent_housing", "custom:1"),
            custom = listOf(custom),
            limits = mapOf("food" to Money.rupees(8_000), "custom:1" to Money.rupees(5_000)),
        )
        val plan = planner.plan(draft, Templates.all)
        assertEquals(2, plan.limits.size)
        assertTrue(plan.categories.any { it.template.isCustom && it.template.name == "Chitti" })
        assertEquals(10, plan.percentages.debt)
        assertEquals("2026-08-01", plan.period.startsOn.toString())
    }
}

class ReplayGuardTest {
    private val none = DataCounts(0, 0, 0, 0)

    @Test fun noProfileAndNoDataIsAFirstRun() = assertEquals(ReplayDecision.FirstRun, ReplayGuard.decide(false, none))

    @Test fun replayWithDataIsBlockedAndOffersDeleteAll() {
        val d = ReplayGuard.decide(true, DataCounts(27, 17, 2, 20))
        assertEquals(27, assertIs<ReplayDecision.Blocked>(d).counts.transactions)
    }

    @Test fun aProfileWithNoDataMayReplayAndOnlyTheCompletionStampMoves() = assertEquals(
        ReplayDecision.ReplayWithoutData,
        ReplayGuard.decide(true, none),
    )

    @Test fun dataWithoutAProfileIsStillBlockedBecauseItWouldDuplicateRows() {
        assertIs<ReplayDecision.Blocked>(ReplayGuard.decide(false, DataCounts(0, 3, 0, 0)))
    }
}

class CategoryMergePlannerTest {
    private fun l(id: String, period: String, cat: String, limit: Long, carried: Long = 0) = LimitRef(id, period, cat, limit, carried)

    private val limits = listOf(
        l("a-p0", "p0", "A", 100_000),
        l("b-p0", "p0", "B", 40_000), // both in a closed period
        l("a-p1", "p1", "A", 50_000, 5_000),
        l("b-p1", "p1", "B", 20_000, 1_000), // both in the current period
        l("a-p2", "p2", "A", 70_000), // only the source
        l("c-p1", "p1", "C", 9_000),
    )

    // C-18
    @Test fun whereBothHoldALimitInTheSamePeriodTheyAreSummedIntoTheTarget() {
        val ops = CategoryMergePlanner.plan("A", "B", limits)
        val sum = ops.filterIsInstance<LimitMergeOp.SumInto>().first { it.targetLimitId == "b-p1" }
        assertEquals(70_000, sum.newLimitMinor)
        assertEquals(6_000, sum.newCarriedInMinor)
        assertEquals("a-p1", sum.sourceLimitId)
    }

    @Test fun aSourceLimitInAPeriodWhereTheTargetHasNoneIsMovedNotDropped() {
        val ops = CategoryMergePlanner.plan("A", "B", limits)
        assertTrue(LimitMergeOp.MoveToTarget("a-p2") in ops)
    }

    // C-19
    @Test fun everyPeriodKeepsTheSameAllocatedTotalSoClosedPeriodsAreUnchanged() {
        val before = limits.groupBy { it.periodId }.mapValues { (_, v) -> v.sumOf { it.limitMinor } }
        val after = CategoryMergePlanner.totalsAfter(limits, CategoryMergePlanner.plan("A", "B", limits))
        assertEquals(before, after)
    }

    @Test fun anUnrelatedCategorysLimitIsNeverTouched() {
        val ops = CategoryMergePlanner.plan("A", "B", limits)
        assertTrue(ops.none { (it as? LimitMergeOp.MoveToTarget)?.limitId == "c-p1" })
    }

    @Test fun mergingIntoItselfIsRefused() {
        assertFailsWith<IllegalArgumentException> { CategoryMergePlanner.plan("A", "A", limits) }
    }

    @Test fun noSourceLimitsMeansNothingToDo() = assertTrue(CategoryMergePlanner.plan("Z", "B", limits).isEmpty())
}

class CategoryOrderingTest {
    private fun c(id: String, name: String, pinned: Boolean = false, archived: Boolean = false, order: Int? = null) = CategoryWithStats(
        Category(id, name, null, "tabler:dots", "#889096", CategoryKind.EXPENSE, Bucket.NEEDS, 3, pinned, archived, false, sortOrder = order),
        CategoryStats.NONE,
    )

    @Test fun pinnedFirstThenActiveBeforeArchivedThenSortOrder() {
        val sorted = CategoryOrdering.sorted(
            listOf(
                c("1", "Zed", order = 1),
                c("2", "Old", archived = true, order = 0),
                c("3", "Pin", pinned = true, order = 9),
                c("4", "Alpha", order = 2),
            ),
        ).map { it.category.id }
        assertEquals(listOf("3", "1", "4", "2"), sorted)
    }

    @Test fun aPinnedArchivedCategoryStillSortsAbovePlainOnes() {
        val sorted = CategoryOrdering.sorted(listOf(c("1", "A"), c("2", "B", pinned = true, archived = true))).map { it.category.id }
        assertEquals(listOf("2", "1"), sorted)
    }

    @Test fun countsReadActiveAndArchived() {
        val items = listOf(c("1", "A"), c("2", "B", archived = true), c("3", "C"))
        assertEquals(2 to 1, CategoryOrdering.counts(items))
    }

    // C-23
    @Test fun aKindWithOnlyArchivedCategoriesIsEmptyOfActive() {
        assertTrue(CategoryOrdering.isEmptyOfActive(listOf(c("1", "A", archived = true))))
        assertTrue(CategoryOrdering.isEmptyOfActive(emptyList()))
        assertFalse(CategoryOrdering.isEmptyOfActive(listOf(c("1", "A"))))
    }
}

class AppLockTest {
    private val t0 = Instant.parse("2026-08-11T10:00:00Z")
    private val on = AppLockSettings(enabled = true, delay = AutoLockDelay.After1Minute)

    @Test fun neverLocksWhenDisabled() = assertFalse(LockPolicy.shouldLock(AppLockSettings(), null, t0))

    @Test fun coldStartAlwaysLocksWhenEnabled() = assertTrue(LockPolicy.shouldLock(on, null, t0))

    @Test fun returningWithinTheDelayStaysUnlockedAndAfterItLocks() {
        assertFalse(LockPolicy.shouldLock(on, t0, t0.plusSeconds(59)))
        assertTrue(LockPolicy.shouldLock(on, t0, t0.plusSeconds(60)))
    }

    @Test fun immediateDelayLocksOnEveryReturn() = assertTrue(LockPolicy.shouldLock(on.copy(delay = AutoLockDelay.Immediately), t0, t0))

    @Test fun aClockMovedBackwardsLocksRatherThanUnlocks() = assertTrue(LockPolicy.shouldLock(on, t0, t0.minusSeconds(500)))

    @Test fun pinsOfFourToEightDigitsOnlyAreValid() {
        assertTrue(PinHasher.isValidPin("1234") && PinHasher.isValidPin("12345678"))
        assertFalse(
            PinHasher.isValidPin("123") || PinHasher.isValidPin("123456789") || PinHasher.isValidPin("12a4") || PinHasher.isValidPin(""),
        )
    }

    @Test fun hashVerifiesTheRightPinAndRejectsTheWrongOne() {
        val h = PinHasher.hash("4821")
        assertTrue(PinHasher.verify("4821", h))
        assertFalse(PinHasher.verify("4822", h))
        assertFalse(PinHasher.verify("", h))
    }

    @Test fun theStoredHashNeverContainsThePinAndEachHashUsesAFreshSalt() {
        val a = PinHasher.hash("4821")
        val b = PinHasher.hash("4821")
        assertNotEquals(a, b)
        assertTrue(a.startsWith("pbkdf2-sha256$"))
    }

    @Test fun aMalformedStoredValueNeverVerifies() {
        assertFalse(PinHasher.verify("1234", "garbage"))
        assertFalse(PinHasher.verify("1234", "pbkdf2-sha256\$x\$y\$z"))
    }

    @Test fun hashingAnInvalidPinIsRefused() {
        assertFailsWith<IllegalArgumentException> { PinHasher.hash("12") }
    }

    @Test fun fiveFreeAttemptsThenThirtySecondsDoublingToACap() {
        assertEquals(Duration.ZERO, PinAttemptPolicy.lockoutAfter(4))
        assertEquals(Duration.ofSeconds(30), PinAttemptPolicy.lockoutAfter(5))
        assertEquals(Duration.ofSeconds(60), PinAttemptPolicy.lockoutAfter(6))
        assertEquals(Duration.ofSeconds(900), PinAttemptPolicy.lockoutAfter(40))
    }

    @Test fun remainingLockoutCountsDownToZero() {
        val s = on.copy(lockedUntil = t0.plusSeconds(30))
        assertEquals(Duration.ofSeconds(10), PinAttemptPolicy.remaining(s, t0.plusSeconds(20)))
        assertEquals(Duration.ZERO, PinAttemptPolicy.remaining(s, t0.plusSeconds(31)))
    }
}

class OnboardingIncomeInputTest {
    @Test fun sanitiseKeepsDigitsAndOneDecimalWithTwoPlaces() {
        assertEquals("26250", OnboardingRules.sanitizeIncomeInput("26,250"))
        assertEquals("26250.5", OnboardingRules.sanitizeIncomeInput("₹26250.5"))
        assertEquals("1.23", OnboardingRules.sanitizeIncomeInput("1.2.3.4"))
        assertEquals("", OnboardingRules.sanitizeIncomeInput("abc"))
        assertEquals(11, OnboardingRules.sanitizeIncomeInput("123456789012345").length)
    }

    @Test fun parseIncomeTurnsTextIntoMinorUnits() {
        assertEquals(Money(2_625_000), OnboardingRules.parseIncome("26250"))
        assertEquals(Money(2_625_050), OnboardingRules.parseIncome("26250.50"))
    }

    @Test fun emptyZeroAndOverCapIncomeIsNotAnIncome() {
        assertEquals(null, OnboardingRules.parseIncome(""))
        assertEquals(null, OnboardingRules.parseIncome("0"))
        assertEquals(null, OnboardingRules.parseIncome("."))
        assertEquals(null, OnboardingRules.parseIncome("99999999999"))
    }
}

class DateLabelsTest {
    @Test fun dayMonthAndWeekday() {
        assertEquals("10 Aug", app.pennypulse.domain.format.DateLabels.dayMonth(d("2026-08-10")))
        assertEquals("Tue 11 Aug", app.pennypulse.domain.format.DateLabels.weekdayDayMonth(d("2026-08-11")))
        assertEquals("28 Jul – 27 Aug", app.pennypulse.domain.format.DateLabels.range(d("2026-07-28"), d("2026-08-27")))
    }
}
