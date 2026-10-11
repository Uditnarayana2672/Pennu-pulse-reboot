package app.pennypulse.domain

import app.pennypulse.domain.category.BudgetLimitValidator
import app.pennypulse.domain.category.CategoryDraft
import app.pennypulse.domain.category.CategoryErrorCode
import app.pennypulse.domain.category.CategoryPeer
import app.pennypulse.domain.category.CategoryValidation
import app.pennypulse.domain.category.CategoryValidator
import app.pennypulse.domain.category.CategoryWarningCode
import app.pennypulse.domain.category.LimitErrorCode
import app.pennypulse.domain.category.NameNormalizer
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.ramp.Ramp
import app.pennypulse.domain.ramp.Rgb
import app.pennypulse.domain.streak.StreakCalculator
import app.pennypulse.domain.streak.StreakEvaluation
import app.pennypulse.domain.streak.StreakSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreakCalculatorTest {
    private fun run(
        today: String,
        vararg logged: String,
        prev: String? = null,
    ): StreakEvaluation = StreakCalculator(clockAt(today)).evaluate(logged.map(::d).toSet(), prev?.let(::d), d(today))

    private fun snap(
        today: String,
        vararg logged: String,
    ): StreakSnapshot = assertIs<StreakEvaluation.Evaluated>(run(today, *logged)).snapshot

    private fun days(
        from: String,
        count: Int,
    ): Array<String> = Array(count) { d(from).plusDays(it.toLong()).toString() }

    @Test fun seedScenarioShowsAFourteenDayStreakWithNothingLoggedToday() {
        val s = StreakCalculator(clockAt("2026-08-11")).evaluate(Seed.createdDates(), today = Seed.asOf)
        val snap = assertIs<StreakEvaluation.Evaluated>(s).snapshot
        assertEquals(14, snap.current)
        assertFalse(snap.loggedToday)
        assertEquals(14, snap.longest)
        assertEquals(2, snap.freezesLeft)
    }

    @Test fun loggingTodayExtendsTheCurrentStreakImmediately() {
        val s = snap("2026-08-11", *days("2026-08-08", 4))
        assertTrue(s.loggedToday)
        assertEquals(4, s.current)
    }

    @Test fun oneMissedDayIsCoveredByAnAutomaticFreezeAndKeepsTheStreak() {
        val s = snap("2026-08-11", "2026-08-07", "2026-08-08", "2026-08-10")
        assertEquals(listOf(d("2026-08-09")), s.freezeDays)
        assertEquals(1, s.freezesLeft)
        assertEquals(3, s.currentThroughYesterday) // 7, 8, 10 earned; 9 frozen, not counted
    }

    @Test fun thirdMissedDayInTheSameMonthBreaksTheStreak() {
        // Logged 1 Aug only, then three missed days with two freezes: 2, 3 frozen; 4 breaks it.
        val s = snap("2026-08-05", "2026-08-01")
        assertEquals(0, s.currentThroughYesterday)
        assertEquals(listOf(d("2026-08-02"), d("2026-08-03")), s.freezeDays)
        assertEquals(0, s.freezesLeft)
    }

    @Test fun freezesResetToTwoOnTheFirstDayOfTheNextMonthAndNeverAccumulate() {
        val s = snap("2026-09-03", "2026-08-30", "2026-08-31", "2026-09-01", "2026-09-02")
        assertEquals(2, s.freezesLeft) // August's leftover freezes are not added to September's two
        assertEquals(d("2026-09-01"), s.freezesResetOn)
    }

    @Test fun aMissedFirstOfTheMonthSpendsOneOfTheFreshTwoFreezes() {
        val s = snap("2026-09-02", "2026-08-30", "2026-08-31")
        assertEquals(1, s.freezesLeft)
        assertEquals(listOf(d("2026-09-01")), s.freezeDays)
    }

    @Test fun unusedFreezesDoNotCarryOverToTheNextMonth() {
        val s = snap("2026-09-10", *days("2026-08-01", 31), "2026-09-01")
        assertTrue(s.freezesLeft <= 2)
    }

    // C-13
    @Test fun appUnopenedForElevenDaysWalksEveryMissedDayInOrderConsumingFreezesThenBreaking() {
        val s = snap("2026-08-20", "2026-08-08", "2026-08-09")
        assertEquals(listOf(d("2026-08-10"), d("2026-08-11")), s.freezeDays)
        assertEquals(0, s.currentThroughYesterday)
        assertEquals(d("2026-08-19"), s.evaluatedThrough)
    }

    @Test fun evaluatingTwiceGivesTheSameResultIsIdempotent() {
        val logged = arrayOf("2026-08-01", "2026-08-02", "2026-08-05")
        assertEquals(snap("2026-08-09", *logged), snap("2026-08-09", *logged))
    }

    @Test fun evaluationDoesNotConsumeFreezesAgainWhenReRunOnALaterDay() {
        val first = snap("2026-08-04", "2026-08-01", "2026-08-02") // 3 frozen
        val later = snap("2026-08-05", "2026-08-01", "2026-08-02") // 3 frozen, 4 frozen
        assertEquals(1, first.freezeDays.size)
        assertEquals(2, later.freezeDays.size)
        assertEquals(first.freezeDays.first(), later.freezeDays.first())
    }

    // C-14
    @Test fun clockMovedBackwardsIsIgnoredAndWritesNothing() {
        val r = run("2026-08-05", "2026-08-01", prev = "2026-08-10")
        assertIs<StreakEvaluation.ClockWentBackwards>(r)
    }

    @Test fun transactionsCreatedInTheFutureNeverEarnADay() {
        val s = snap("2026-08-05", "2026-08-04", "2026-08-09")
        assertEquals(1, s.currentThroughYesterday)
        assertFalse(s.loggedToday)
    }

    @Test fun backfillingAPastDateEarnsNothingBecauseTheStreakKeysOnCreationDate() {
        // The caller passes creation dates only: a txn dated 2026-08-01 but created 2026-08-11 is {08-11}.
        val s = snap("2026-08-11", "2026-08-11")
        assertEquals(1, s.current)
        assertEquals(1, s.longest)
    }

    @Test fun missedYesterdayIsOfferedAfterExactlyOneMissedDayEvenWhenAFreezeCoveredIt() {
        val s = snap("2026-08-11", "2026-08-08", "2026-08-09")
        assertTrue(s.missedYesterday)
        assertTrue(s.freezeAvailable)
    }

    @Test fun missedYesterdayIsNotOfferedAfterTwoMissedDays() {
        assertFalse(snap("2026-08-11", "2026-08-07", "2026-08-08").missedYesterday)
    }

    @Test fun freezesSpentOnLaterGapsAreRecordedInOrder() {
        val s =
            snap(
                "2026-08-11",
                "2026-08-01",
                "2026-08-02",
                "2026-08-03",
                "2026-08-04",
                "2026-08-05",
                "2026-08-06",
                "2026-08-07",
                "2026-08-09",
            )
        assertEquals(listOf(d("2026-08-08"), d("2026-08-10")), s.freezeDays)
        assertEquals(0, s.freezesLeft)
    }

    @Test fun missedYesterdayFlagIsFalseWhenYesterdayWasLogged() {
        assertFalse(snap("2026-08-11", "2026-08-09", "2026-08-10").missedYesterday)
    }

    @Test fun noLoggedDaysAtAllGivesAnEmptyStreak() {
        val s = snap("2026-08-11")
        assertEquals(0, s.current)
        assertEquals(0, s.longest)
        assertNull(s.lastActiveDate)
        assertFalse(s.missedYesterday)
    }

    @Test fun longestKeepsTheBestRunEvenAfterABreak() {
        val s = snap("2026-08-30", *days("2026-08-01", 10), "2026-08-29")
        assertEquals(10, s.longest)
    }
}

class CategoryRulesTest {
    private fun peer(
        id: String,
        name: String,
        archived: Boolean = false,
        pinned: Boolean = false,
        kind: CategoryKind = CategoryKind.EXPENSE,
    ) = CategoryPeer(id, name, kind, archived, pinned)

    private fun draft(
        name: String,
        pinned: Boolean = false,
        kind: CategoryKind = CategoryKind.EXPENSE,
        id: String? = null,
    ) = CategoryDraft(id, name, kind, pinned)

    // C-16
    @Test fun normalisationTrimsLowercasesCollapsesWhitespaceAndFoldsUnicode() {
        assertEquals("food", NameNormalizer.normalize("  Food "))
        assertEquals("cafe & chai", NameNormalizer.normalize("Cafe   &\tchai"))
        assertEquals("fi", NameNormalizer.normalize("ﬁ")) // NFKC ligature
        assertEquals("ａ".let { NameNormalizer.normalize(it) }, "a") // full-width letter
    }

    @Test fun duplicateDifferingOnlyByCaseAndSpacesIsAHardBlock() {
        val r = CategoryValidator.validate(draft("  FOOD "), listOf(peer("1", "Food")))
        assertEquals(CategoryErrorCode.DUPLICATE_CATEGORY_NAME, assertIs<CategoryValidation.Error>(r).code)
    }

    @Test fun emptyNameIsAValidationError() {
        val r = CategoryValidator.validate(draft("   "), emptyList())
        assertEquals(CategoryErrorCode.VALIDATION_ERROR, assertIs<CategoryValidation.Error>(r).code)
    }

    @Test fun sameNameInAnotherKindIsAllowed() {
        val r = CategoryValidator.validate(draft("Refund", kind = CategoryKind.INCOME), listOf(peer("1", "Refund")))
        assertEquals(CategoryValidation.Ok, r)
    }

    @Test fun editingACategoryDoesNotCollideWithItself() {
        assertEquals(CategoryValidation.Ok, CategoryValidator.validate(draft("Food", id = "1"), listOf(peer("1", "Food"))))
    }

    @Test fun nearDuplicateIsASoftWarningThatCanBeForced() {
        val peers = listOf(peer("1", "Groceries"))
        val warn = CategoryValidator.validate(draft("Grocery"), peers)
        assertEquals(CategoryWarningCode.NEAR_DUPLICATE_CATEGORY, assertIs<CategoryValidation.Warning>(warn).code)
        assertEquals(CategoryValidation.Ok, CategoryValidator.validate(draft("Grocery"), peers, forceNearDuplicate = true))
    }

    @Test fun substringEitherWayCountsAsNear() {
        assertTrue(CategoryValidator.isNearDuplicate("rent & housing", "rent"))
        assertTrue(CategoryValidator.isNearDuplicate("rent", "rent & housing"))
        assertFalse(CategoryValidator.isNearDuplicate("food", "fun"))
    }

    @Test fun fiveLettersSharingFourLeadingCharactersAreNear() = assertTrue(CategoryValidator.isNearDuplicate("shopping", "shoppers"))

    @Test fun shortNamesDoNotTriggerTheFirstFourRule() = assertFalse(CategoryValidator.isNearDuplicate("fxyz", "fab"))

    @Test fun fifthPinnedCategoryOfAKindIsRejected() {
        val peers = (1..4).map { peer("$it", "Cat$it", pinned = true) } + peer("9", "Other thing")
        val r = CategoryValidator.validate(draft("Brand new", pinned = true), peers)
        assertEquals(CategoryErrorCode.PIN_LIMIT_REACHED, assertIs<CategoryValidation.Error>(r).code)
        assertEquals(CategoryValidation.Ok, CategoryValidator.validate(draft("Brand new", pinned = false), peers))
    }

    // C-17
    @Test fun nameCollidingWithAnArchivedCategoryIsAllowedButWarns() {
        val r = CategoryValidator.validate(draft("Gifts"), listOf(peer("1", "Gifts", archived = true)))
        assertEquals(CategoryWarningCode.ARCHIVED_NAME_COLLISION, assertIs<CategoryValidation.Warning>(r).code)
    }

    // C-22
    @Test fun changingTheBucketToExcludedWhileALimitExistsIsBlocked() {
        val r = CategoryValidator.validateBucketChange(Bucket.EXCLUDED, hasLiveLimit = true)
        assertEquals(CategoryErrorCode.EXCLUDED_WITH_LIVE_LIMIT, assertIs<CategoryValidation.Error>(r).code)
        assertEquals(CategoryValidation.Ok, CategoryValidator.validateBucketChange(Bucket.EXCLUDED, hasLiveLimit = false))
        assertEquals(CategoryValidation.Ok, CategoryValidator.validateBucketChange(Bucket.WANTS, hasLiveLimit = true))
    }

    @Test fun hardDeleteIsBlockedByAnyTransactionOrAnyLimitInAnyPeriodOrBySystemStatus() {
        assertEquals(CategoryValidation.Ok, CategoryValidator.canHardDelete(0, 0, false))
        assertEquals(
            CategoryErrorCode.CATEGORY_NOT_EMPTY,
            assertIs<CategoryValidation.Error>(CategoryValidator.canHardDelete(3, 0, false)).code,
        )
        assertEquals(
            CategoryErrorCode.CATEGORY_NOT_EMPTY,
            assertIs<CategoryValidation.Error>(CategoryValidator.canHardDelete(0, 1, false)).code,
        )
        assertEquals(
            CategoryErrorCode.SYSTEM_CATEGORY,
            assertIs<CategoryValidation.Error>(CategoryValidator.canHardDelete(0, 0, true)).code,
        )
    }

    @Test fun limitsAreRefusedOnIncomeAndExcludedCategories() {
        assertEquals(LimitErrorCode.INCOME_CATEGORY_NOT_BUDGETABLE, BudgetLimitValidator.validate(CategoryKind.INCOME, null))
        assertEquals(LimitErrorCode.EXCLUDED_CATEGORY_NOT_BUDGETABLE, BudgetLimitValidator.validate(CategoryKind.EXPENSE, Bucket.EXCLUDED))
        assertNull(BudgetLimitValidator.validate(CategoryKind.EXPENSE, Bucket.WANTS))
    }
}

class RampTest {
    @Test fun endpointsMatchTheCompStops() {
        assertEquals(Rgb(40, 150, 90), Ramp.at(0))
        assertEquals(Rgb(190, 40, 42), Ramp.at(1000))
        assertEquals(Rgb(67, 193, 122), Ramp.at(330))
    }

    @Test fun valuesOutsideZeroToOneHundredPercentClamp() {
        assertEquals(Ramp.at(0), Ramp.at(-50))
        assertEquals(Ramp.at(1000), Ramp.at(5000))
    }

    @Test fun midpointBetweenTwoStopsInterpolates() {
        // halfway between 33% and 52%: 42.5% -> 425 tenths
        val c = Ramp.at(425)
        assertTrue(c.r in 67..190 && c.g in 193..210 && c.b in 96..122)
    }

    @Test fun inkIsDarkOnTheLightGreenAndLightOnTheDeepRed() {
        assertTrue(Ramp.prefersDarkInk(Ramp.at(520)))
        assertFalse(Ramp.prefersDarkInk(Ramp.at(1000)))
    }
}
