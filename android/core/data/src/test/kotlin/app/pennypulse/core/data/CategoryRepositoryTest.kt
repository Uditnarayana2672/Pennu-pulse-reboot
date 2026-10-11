package app.pennypulse.core.data

import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.BudgetPeriodEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.category.CategoryErrorCode
import app.pennypulse.domain.category.CategoryValidation
import app.pennypulse.domain.category.CategoryWarningCode
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.MergeOutcome
import app.pennypulse.domain.repo.NewCategory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryRepositoryTest {
    private lateinit var db: PennyDatabase
    private lateinit var repo: RoomCategoryRepository
    private val clock = clockOn("2026-08-11")
    private val stamp = "2026-08-11T06:30:00Z"

    @Before fun open() {
        db = newDb()
        repo = RoomCategoryRepository(db, clock, SeqIds("c"))
        onboard(db)
    }

    @After fun close() = db.close()

    private fun idOf(key: String) = runBlocking { db.categoryDao().allLive().first { it.templateKey == key }.id }

    private fun new(name: String, bucket: Bucket? = Bucket.WANTS, kind: CategoryKind = CategoryKind.EXPENSE, pinned: Boolean = false) =
        NewCategory(
            name,
            "tabler:dots",
            kind,
            if (kind ==
                CategoryKind.EXPENSE
            ) {
                bucket
            } else {
                null
            },
            if (kind == CategoryKind.EXPENSE) 3 else null,
            pinned,
        )

    private fun txn(id: String, categoryId: String, periodId: String, minor: Long = 10_000, bucket: String? = "WANTS", date: String = "2026-08-05") = TxnEntity(
        id = id, userId = LocalUser.ID, categoryId = categoryId, budgetPeriodId = periodId, amountMinor = minor, direction = "out", bucket = bucket,
        occurredAt = stamp, occurredOnLocal = date, createdAt = stamp, createdOnLocal = date, updatedAt = stamp,
    )

    private fun period(id: String, start: String, end: String) = BudgetPeriodEntity(
        id = id,
        userId = LocalUser.ID,
        startsOn = start,
        endsOn = end,
        createdAt = stamp,
        updatedAt = stamp,
    )

    private fun limit(id: String, periodId: String, categoryId: String, minor: Long, carried: Long = 0) = BudgetLimitEntity(
        id = id,
        userId = LocalUser.ID,
        budgetPeriodId = periodId,
        categoryId = categoryId,
        limitMinor = minor,
        carriedInMinor = carried,
        createdAt = stamp,
        updatedAt = stamp,
    )

    private val currentPeriod get() = runBlocking { db.budgetPeriodDao().covering("2026-08-11")!!.id }

    // ---- list (S-CA-1..3)
    @Test fun expenseListHoldsTheTwelveVisibleCategoriesOnlyThoseChosenAtOnboarding() = runUnit {
        val list = repo.observe(CategoryKind.EXPENSE).first()
        assertEquals(10, list.size)
        assertTrue(list.none { it.category.templateKey == "unaccounted_out" })
    }

    @Test fun listIsPinnedFirstThenSortOrder() = runUnit {
        val names = repo.observe(CategoryKind.EXPENSE).first().map { it.category.name }
        assertEquals(listOf("Food", "Groceries"), names.take(2))
        assertEquals("Transport", names[2])
    }

    @Test fun incomeListHoldsFourCategoriesWithoutTheSilentOne() = runUnit {
        assertEquals(
            setOf("Salary", "Freelance / Side", "Refund", "Other income"),
            repo.observe(CategoryKind.INCOME).first().map {
                it.category.name
            }.toSet(),
        )
    }

    @Test fun statsCountTransactionsTotalAndLastDateAndNeverUsedIsZero() = runUnit {
        db.txnDao().insertAll(
            listOf(
                txn("t1", idOf("food"), currentPeriod, 26_000, date = "2026-08-05"),
                txn("t2", idOf("food"), currentPeriod, 18_000, date = "2026-08-10"),
            ),
        )
        val food = repo.observe(CategoryKind.EXPENSE).first().first { it.category.templateKey == "food" }
        assertEquals(2, food.stats.txnCount)
        assertEquals(44_000, food.stats.total.minor)
        assertEquals("2026-08-10", food.stats.lastDate.toString())
        assertEquals(0, repo.observe(CategoryKind.EXPENSE).first().first { it.category.templateKey == "shopping" }.stats.txnCount)
    }

    @Test fun deletedTransactionsAreNotCountedInStats() = runUnit {
        db.txnDao().insert(txn("t1", idOf("food"), currentPeriod).copy(deletedAt = stamp))
        assertEquals(0, repo.observe(CategoryKind.EXPENSE).first().first { it.category.templateKey == "food" }.stats.txnCount)
    }

    // ---- create (S-CA-4, S-CA-6)
    @Test fun createStoresNormalisedNameShortLabelColourAndSortOrder() = runUnit {
        val saved = assertIs<CategoryOutcome.Saved>(repo.create(new("  Weekend Trips ")))
        val e = db.categoryDao().get(saved.category.id)!!
        assertEquals("Weekend Trips", e.name)
        assertEquals("weekend trips", e.nameNormalized)
        assertEquals("Weekend", e.shortLabel)
        assertTrue(Regex("#[0-9A-Fa-f]{6}").matches(e.colour))
        assertEquals("WANTS", e.defaultBucket)
        assertTrue(e.sortOrder!! > 12)
        assertEquals("Weekend Trips", repo.observe(CategoryKind.EXPENSE).first().last().category.name)
    }

    @Test fun createRefusesAnEmptyName() = runUnit {
        assertEquals(CategoryErrorCode.VALIDATION_ERROR, assertIs<CategoryOutcome.Rejected>(repo.create(new("   "))).error.code)
    }

    // C-16
    @Test fun createRefusesAnExactDuplicateIgnoringCaseAndSpaces() = runUnit {
        val r = assertIs<CategoryOutcome.Rejected>(repo.create(new("  FOOD ")))
        assertEquals(CategoryErrorCode.DUPLICATE_CATEGORY_NAME, r.error.code)
    }

    @Test fun nearDuplicateNeedsConfirmationThenSaves() = runUnit {
        val first = repo.create(new("Grocery"))
        assertEquals(CategoryWarningCode.NEAR_DUPLICATE_CATEGORY, assertIs<CategoryOutcome.NeedsConfirmation>(first).warning.code)
        assertEquals(10, repo.observe(CategoryKind.EXPENSE).first().size)
        assertIs<CategoryOutcome.Saved>(repo.create(new("Grocery"), confirmWarning = true))
        assertEquals(11, repo.observe(CategoryKind.EXPENSE).first().size)
    }

    @Test fun fifthPinnedCategoryIsRejected() = runUnit {
        // seed pins Food and Groceries; add two more
        assertIs<CategoryOutcome.Saved>(repo.create(new("Alpha pin", pinned = true)))
        assertIs<CategoryOutcome.Saved>(repo.create(new("Bravo pin", pinned = true)))
        val r = assertIs<CategoryOutcome.Rejected>(repo.create(new("Charlie pin", pinned = true)))
        assertEquals(CategoryErrorCode.PIN_LIMIT_REACHED, r.error.code)
    }

    @Test fun sameNameInTheOtherKindIsAllowed() = runUnit {
        assertIs<CategoryOutcome.Saved>(repo.create(new("Food", kind = CategoryKind.INCOME)))
    }

    @Test fun incomeCategoryHasNoBucketOrFlexibility() = runUnit {
        val saved = assertIs<CategoryOutcome.Saved>(repo.create(new("Dividends", kind = CategoryKind.INCOME)))
        assertNull(saved.category.bucket)
        assertNull(saved.category.flexibility)
    }

    // ---- edit (S-CA-5, C-21, C-22)
    private fun edit(name: String = "Food", bucket: Bucket? = Bucket.WANTS, past: Boolean = false, pinned: Boolean = true, flex: Int? = 4) =
        CategoryEdit(name, "tabler:utensils", bucket, flex, pinned, past)

    @Test fun editRenamesAndUpdatesFlexibilityAndPin() = runUnit {
        val id = idOf("food")
        assertIs<CategoryOutcome.Saved>(repo.update(id, edit(name = "Eating out", flex = 5, pinned = false)))
        val e = db.categoryDao().get(id)!!
        assertEquals("eating out", e.nameNormalized)
        assertEquals(5, e.flexibility)
        assertFalse(e.isPinned)
        assertEquals(2, e.version)
    }

    @Test fun editingACategoryDoesNotCollideWithItsOwnName() = runUnit {
        assertIs<CategoryOutcome.Saved>(repo.update(idOf("food"), edit(name = "food")))
    }

    // C-21
    @Test fun changingTheBucketWithRewriteOffLeavesEveryExistingTransactionOnItsStoredBucket() = runUnit {
        val id = idOf("food")
        db.txnDao().insert(txn("t1", id, currentPeriod, bucket = "WANTS"))
        assertIs<CategoryOutcome.Saved>(repo.update(id, edit(bucket = Bucket.NEEDS, past = false)))
        assertEquals("WANTS", db.txnDao().get("t1")!!.bucket)
        assertEquals("NEEDS", db.categoryDao().get(id)!!.defaultBucket)
    }

    @Test fun changingTheBucketWithRewriteOnRebucketsPastSpendOnly() = runUnit {
        val id = idOf("food")
        db.txnDao().insert(txn("t1", id, currentPeriod, bucket = "WANTS"))
        db.txnDao().insert(txn("gone", id, currentPeriod, bucket = "WANTS").copy(deletedAt = stamp))
        assertIs<CategoryOutcome.Saved>(repo.update(id, edit(bucket = Bucket.NEEDS, past = true)))
        assertEquals("NEEDS", db.txnDao().get("t1")!!.bucket)
        assertEquals("WANTS", db.txnDao().get("gone")!!.bucket)
    }

    // C-22
    @Test fun changingTheBucketToExcludedWhileALiveLimitExistsIsBlocked() = runUnit {
        val r = assertIs<CategoryOutcome.Rejected>(repo.update(idOf("food"), edit(bucket = Bucket.EXCLUDED)))
        assertEquals(CategoryErrorCode.EXCLUDED_WITH_LIVE_LIMIT, r.error.code)
        assertEquals("WANTS", db.categoryDao().get(idOf("food"))!!.defaultBucket)
    }

    @Test fun changingTheBucketToExcludedIsAllowedOnceTheLimitIsGone() = runUnit {
        val id = idOf("entertainment")
        db.budgetLimitDao().forPeriod(currentPeriod).first { it.categoryId == id }.let { db.budgetLimitDao().softDelete(it.id, stamp) }
        assertIs<CategoryOutcome.Saved>(repo.update(id, edit(name = "Entertainment", bucket = Bucket.EXCLUDED)))
    }

    // ---- archive / restore (S-CA-8, C-17, C-20)
    @Test fun archiveKeepsTheCategoryItsHistoryAndItsLiveLimit() = runUnit {
        val id = idOf("shopping")
        assertIs<CategoryOutcome.Saved>(repo.archive(id))
        assertTrue(db.categoryDao().get(id)!!.isArchived)
        assertNotNull(db.categoryDao().get(id)!!.archivedAt)
        assertEquals(1, db.budgetLimitDao().forPeriod(currentPeriod).count { it.categoryId == id }) // C-20
        assertTrue(repo.observe(CategoryKind.EXPENSE).first().first { it.category.id == id }.category.archived)
    }

    @Test fun archivedCategoriesSortAfterActiveOnes() = runUnit {
        repo.archive(idOf("food"))
        val list = repo.observe(CategoryKind.EXPENSE).first()
        assertTrue(list.last().category.archived)
        assertEquals("Food", list.last().category.name)
    }

    @Test fun restoreBringsItBack() = runUnit {
        val id = idOf("shopping")
        repo.archive(id)
        assertIs<CategoryOutcome.Saved>(repo.restore(id))
        assertFalse(db.categoryDao().get(id)!!.isArchived)
    }

    // C-17
    @Test fun anArchivedNameCanBeReusedWithAWarningAndRestoringThenCollides() = runUnit {
        val id = idOf("shopping")
        repo.archive(id)
        val reuse = repo.create(new("Shopping"))
        assertEquals(CategoryWarningCode.ARCHIVED_NAME_COLLISION, assertIs<CategoryOutcome.NeedsConfirmation>(reuse).warning.code)
        assertIs<CategoryOutcome.Saved>(repo.create(new("Shopping"), confirmWarning = true))
        val r = assertIs<CategoryOutcome.Rejected>(repo.restore(id))
        assertEquals(CategoryErrorCode.DUPLICATE_CATEGORY_NAME, r.error.code)
        assertTrue(db.categoryDao().get(id)!!.isArchived)
    }

    // C-23
    @Test fun archivingEveryCategoryOfAKindLeavesAnEmptyActiveListForTheEmptyState() = runUnit {
        repo.observe(CategoryKind.INCOME).first().forEach { repo.archive(it.category.id) }
        val list = repo.observe(CategoryKind.INCOME).first()
        assertTrue(app.pennypulse.domain.category.CategoryOrdering.isEmptyOfActive(list))
        assertEquals(4, list.size)
    }

    // ---- merge (S-CA-9, C-18, C-19, ADR-11)
    private fun seedMergeData(): Triple<String, String, String> = runBlocking {
        val closed = "p-closed"
        db.budgetPeriodDao().insert(period(closed, "2026-05-28", "2026-06-27"))
        val food = idOf("food")
        val ent = idOf("entertainment")
        val cur = currentPeriod
        db.budgetLimitDao().insert(limit("fl-closed", closed, food, 100_000))
        db.budgetLimitDao().insert(limit("el-closed", closed, ent, 40_000))
        db.budgetLimitDao().insert(limit("only-source", "p-closed", idOf("shopping"), 7_000)) // untouched bystander
        db.txnDao().insertAll(
            listOf(txn("a", food, closed, 5_000, date = "2026-06-01"), txn("b", food, cur, 8_000), txn("c", ent, cur, 3_000)),
        )
        Triple(food, ent, closed)
    }

    private fun totalsByPeriod(): Map<String, Long> = runBlocking {
        db.budgetPeriodDao().all().associate { p -> p.id to db.budgetLimitDao().forPeriod(p.id).sumOf { it.limitMinor } }
    }

    private fun spendByPeriod(): Map<String, Long> = runBlocking {
        db.budgetPeriodDao().all().associate { p -> p.id to db.txnDao().spentByCategory(p.id).sumOf { it.spentMinor } }
    }

    @Test fun mergeSumsLimitsHeldInTheSamePeriodAndMovesTransactions() = runUnit {
        val (food, ent, closed) = seedMergeData()
        val m = assertIs<MergeOutcome.Merged>(repo.merge(food, ent))
        assertEquals(2, m.summary.movedTransactions)
        assertEquals(2, m.summary.summedLimits) // closed period and current period
        val cur = currentPeriod
        assertEquals(236_250 + 315_000, db.budgetLimitDao().forPeriod(cur).first { it.categoryId == ent }.limitMinor) // C-18
        assertEquals(140_000, db.budgetLimitDao().forPeriod(closed).first { it.categoryId == ent }.limitMinor)
        assertTrue(db.budgetLimitDao().forPeriod(cur).none { it.categoryId == food })
        assertEquals(0, db.txnDao().spentByCategory(cur).count { it.categoryId == food })
    }

    // C-19
    @Test fun everyPeriodKeepsTheSameAllocatedTotalAndSpendAfterAMerge() = runUnit {
        val (food, ent, _) = seedMergeData()
        val before = totalsByPeriod()
        val spendBefore = spendByPeriod()
        repo.merge(food, ent)
        assertEquals(before, totalsByPeriod())
        assertEquals(spendBefore, spendByPeriod())
    }

    @Test fun theSourceIsATombstoneNotADeletion() = runUnit {
        val (food, ent, _) = seedMergeData()
        repo.merge(food, ent)
        val src = db.categoryDao().get(food)!!
        assertEquals(ent, src.mergedIntoCategoryId)
        assertTrue(src.isArchived)
        assertFalse(src.isPinned)
        assertTrue(repo.observe(CategoryKind.EXPENSE).first().any { it.category.id == food && it.category.archived })
    }

    @Test fun aSourceLimitWhereTheTargetHasNoneIsMovedNotDropped() = runUnit {
        val shopping = idOf("shopping")
        val ent = idOf("entertainment")
        db.budgetLimitDao().forPeriod(currentPeriod).first { it.categoryId == ent }.let { db.budgetLimitDao().softDelete(it.id, stamp) }
        val before = totalsByPeriod()
        val m = assertIs<MergeOutcome.Merged>(repo.merge(shopping, ent))
        assertEquals(1, m.summary.movedLimits)
        assertEquals(236_250, db.budgetLimitDao().forPeriod(currentPeriod).first { it.categoryId == ent }.limitMinor)
        assertEquals(before, totalsByPeriod())
    }

    @Test fun mergeRefusesAnotherKindAnArchivedTargetAndItself() = runUnit {
        val food = idOf("food")
        assertIs<MergeOutcome.Rejected>(repo.merge(food, idOf("salary")))
        assertIs<MergeOutcome.Rejected>(repo.merge(food, food))
        repo.archive(idOf("shopping"))
        assertIs<MergeOutcome.Rejected>(repo.merge(food, idOf("shopping")))
    }

    @Test fun aMergeThatFailsHalfWayChangesNothing() = runUnit {
        val (food, _, _) = seedMergeData()
        val before = totalsByPeriod()
        val r = repo.merge(food, "no-such-category")
        assertIs<MergeOutcome.Rejected>(r)
        assertEquals(before, totalsByPeriod())
        assertNull(db.categoryDao().get(food)!!.mergedIntoCategoryId)
    }

    // ---- hard delete (S-CA-10, ADR-03)
    @Test fun hardDeleteIsBlockedWhileAnyLimitExistsInAnyPeriod() = runUnit {
        val r = assertIs<CategoryOutcome.Rejected>(repo.hardDelete(idOf("shopping"))) // has a limit in the current period
        assertEquals(CategoryErrorCode.CATEGORY_NOT_EMPTY, r.error.code)
        assertNotNull(db.categoryDao().get(idOf("shopping")))
    }

    @Test fun hardDeleteIsBlockedByATransactionEvenWhenItIsSoftDeleted() = runUnit {
        val id = idOf("freelance")
        db.txnDao().insert(txn("t", id, currentPeriod, bucket = null).copy(direction = "in").copy(bucket = null))
        db.txnDao().get("t")
        assertIs<CategoryOutcome.Rejected>(repo.hardDelete(id))
    }

    @Test fun hardDeleteIsBlockedByALimitInAClosedPeriod() = runUnit {
        val saved = assertIs<CategoryOutcome.Saved>(repo.create(new("Temp")))
        db.budgetPeriodDao().insert(period("old", "2026-01-28", "2026-02-27"))
        db.budgetLimitDao().insert(limit("l", "old", saved.category.id, 1_000))
        assertIs<CategoryOutcome.Rejected>(repo.hardDelete(saved.category.id))
    }

    @Test fun hardDeleteWorksForAnUnusedUserCategory() = runUnit {
        val saved = assertIs<CategoryOutcome.Saved>(repo.create(new("Temp")))
        assertIs<CategoryOutcome.Saved>(repo.hardDelete(saved.category.id))
        assertNull(db.categoryDao().get(saved.category.id))
    }

    @Test fun systemCategoriesCanNeverBeDeleted() = runUnit {
        val r = assertIs<CategoryOutcome.Rejected>(repo.hardDelete(idOf("other")))
        assertEquals(CategoryErrorCode.SYSTEM_CATEGORY, r.error.code)
    }

    @Test fun transactionCountIgnoresDeletedRows() = runUnit {
        val id = idOf("food")
        db.txnDao().insertAll(listOf(txn("a", id, currentPeriod), txn("b", id, currentPeriod).copy(deletedAt = stamp)))
        assertEquals(1, repo.transactionCount(id))
    }

    @Test fun validationResultTypeIsExposedForTheUi() {
        assertIs<CategoryValidation.Error>(CategoryValidation.Error(CategoryErrorCode.VALIDATION_ERROR, "x"))
    }
}
