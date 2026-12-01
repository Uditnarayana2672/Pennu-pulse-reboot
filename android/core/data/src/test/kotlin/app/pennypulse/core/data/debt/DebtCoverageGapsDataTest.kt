package app.pennypulse.core.data.debt

import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.BudgetLimitEntity
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.PennyResult
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * P18 test-author: data-level gaps. Same world as DebtLimitsTest: on 2026-08-11 the period is 2026-07-28..2026-08-27 (salary day 28),
 * and an EMI of 4,200 due on the 5th puts one EMI in each period.
 */
@RunWith(RobolectricTestRunner::class)
class DebtCoverageGapsDataTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")
    private val emi = Money.rupees(4_200)
    private val stamp = "2026-08-11T06:30:00Z"
    private val ids = SeqIds("g")

    private fun categories() = RoomCategoryRepository(db, clock, ids)

    private fun budget() = BudgetRepository(db, clock, ids)

    private fun storeAt(at: Clock = clock) = RoomDebtStore(db, at, DebtLimitSync(db, at, ids))

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private fun emiInput(
        amount: Money = emi,
        last: String = "2027-06",
        dueDay: Int? = 5,
    ) = DebtInput(DebtType.EMI, emiAmount = amount, lastDueMonth = YearMonth.parse(last), dueDay = dueDay)

    private suspend fun newDebt(
        name: String = "Bike loan",
        debt: DebtInput? = emiInput(),
        bucket: Bucket = Bucket.DEBT,
    ): String =
        assertIs<CategoryOutcome.Saved>(
            categories().create(NewCategory(name, "tabler:dots", CategoryKind.EXPENSE, bucket, 5, false, debt), confirmWarning = true),
        ).category.id

    private suspend fun currentId() = db.budgetPeriodDao().covering("2026-08-11")!!.id

    private suspend fun limitOf(
        periodId: String,
        categoryId: String,
    ) = db.budgetLimitDao().find(periodId, categoryId)

    private suspend fun addPeriod(
        id: String,
        start: String,
        end: String,
    ): String {
        val template = db.budgetPeriodDao().all().first()
        db.budgetPeriodDao().insert(template.copy(id = id, startsOn = start, endsOn = end, carriedFromBudgetPeriodId = null, metadata = "{}"))
        return id
    }

    private suspend fun handLimit(
        id: String,
        periodId: String,
        categoryId: String,
        minor: Long = 100_000,
    ) = db.budgetLimitDao().insert(
        BudgetLimitEntity(
            id = id,
            userId = LocalUser.ID,
            budgetPeriodId = periodId,
            categoryId = categoryId,
            limitMinor = minor,
            createdAt = stamp,
            updatedAt = stamp,
        ),
    )

    private suspend fun spend(
        id: String,
        categoryId: String,
        on: String,
        minor: Long,
        direction: String = "out",
        excluded: Boolean = false,
        deletedAt: String? = null,
    ) = db.txnDao().insert(
        TxnEntity(
            id = id, userId = LocalUser.ID, categoryId = categoryId, budgetPeriodId = currentId(), amountMinor = minor, direction = direction,
            bucket = if (direction ==
                "out"
            ) {
                "DEBT"
            } else {
                null
            },
            occurredAt = stamp, occurredOnLocal = on, createdAt = stamp, createdOnLocal = on, updatedAt = stamp,
            isExcluded = excluded, deletedAt = deletedAt,
        ),
    )

    private suspend fun period(id: String) = db.budgetLimitDao().forPeriod(id)

    // ---- closed periods never change

    @Test fun aPeriodEndingTodayIsStillOpen_andTheDayAfterItIsClosed() = runUnit {
        val id = newDebt()
        val current = currentId()
        assertEquals(emi.minor, limitOf(current, id)!!.limitMinor)
        val detail = storeAt().find(id)!!.detail
        val lastDay = clockOn("2026-08-27")
        assertIs<PennyResult.Ok<Unit>>(storeAt(lastDay).save(detail.copy(emiAmount = Money.rupees(5_000))))
        assertEquals(Money.rupees(5_000).minor, limitOf(current, id)!!.limitMinor, "the period's last day: still open")
        val after = clockOn("2026-08-28")
        assertIs<PennyResult.Ok<Unit>>(storeAt(after).save(detail.copy(emiAmount = Money.rupees(6_000))))
        assertEquals(Money.rupees(5_000).minor, limitOf(current, id)!!.limitMinor, "the day after: closed, untouched")
    }

    @Test fun archiveRestoreTypeChangeAndEditsNeverTouchAClosedPeriod() = runUnit {
        val id = newDebt()
        val closed = addPeriod("closed", "2026-06-28", "2026-07-27")
        db.budgetLimitDao().insert(
            BudgetLimitEntity(
                id = "closed-limit",
                userId = LocalUser.ID,
                budgetPeriodId = closed,
                categoryId = id,
                limitMinor = 111_100,
                flexibilityOverride = 1,
                createdAt = stamp,
                updatedAt = stamp,
            ),
        )
        val frozen = period(closed)

        // What a closed period shows: amounts, flexibility and whether the row lives. A bucket change only freezes the old bucket into
        // the row's metadata (ADR-02), which keeps the closed period reading as it did.
        suspend fun shape() = period(closed).map { Triple(it.limitMinor, it.flexibilityOverride, it.deletedAt) }
        val frozenShape = shape()
        assertIs<CategoryOutcome.Saved>(categories().archive(id))
        assertEquals(frozen, period(closed), "archive")
        assertIs<CategoryOutcome.Saved>(categories().restore(id))
        assertEquals(frozen, period(closed), "restore")
        assertIs<PennyResult.Ok<Unit>>(storeAt().save(storeAt().find(id)!!.detail.copy(emiAmount = Money.rupees(9_999))))
        assertEquals(frozen, period(closed), "edit EMI")
        budget().prepareCurrent()
        assertEquals(frozen, period(closed), "prepareCurrent")
        assertIs<CategoryOutcome.Saved>(categories().update(id, CategoryEdit("Bike loan", "tabler:dots", Bucket.WANTS, 4, false), confirmWarning = true))
        assertEquals(frozenShape, shape(), "Debt to Want")
        assertTrue(period(closed).single().metadata.contains("DEBT"), "the closed limit keeps reading as Debt")
        assertIs<CategoryOutcome.Saved>(
            categories().update(id, CategoryEdit("Bike loan", "tabler:dots", Bucket.DEBT, null, false, debt = emiInput()), confirmWarning = true),
        )
        assertEquals(frozenShape, shape(), "Want to Debt")
        storeAt().remove(id)
        assertEquals(frozenShape, shape(), "remove schedule")
        assertEquals(1, frozen.single().flexibilityOverride)
    }

    // ---- sync is stable and follows edits both ways

    @Test fun syncingTwiceChangesNothing_noVersionBumpNoNewRows() = runUnit {
        val id = newDebt()
        val next = assertNotNull(budget().nextPeriodId(currentId()))
        val before = period(currentId()) + period(next)
        val schedule = db.debtDao().find(id)
        budget().prepareCurrent()
        budget().prepareCurrent()
        assertEquals(before, period(currentId()) + period(next))
        assertEquals(schedule, db.debtDao().find(id))
        assertEquals(1, db.budgetLimitDao().forPeriod(currentId()).count { it.categoryId == id })
    }

    @Test fun shorteningTheEmiRemovesLaterLimits_andLengtheningBringsThemBack() = runUnit {
        val id = newDebt(debt = emiInput(last = "2027-06"))
        val sep = addPeriod("sep", "2026-08-28", "2026-09-27")
        val oct = addPeriod("oct", "2026-09-28", "2026-10-27")
        storeAt().save(storeAt().find(id)!!.detail)
        assertNotNull(limitOf(oct, id))
        val detail = storeAt().find(id)!!.detail
        assertIs<PennyResult.Ok<Unit>>(storeAt().save(detail.copy(lastDueMonth = YearMonth.of(2026, 9))))
        assertNotNull(limitOf(currentId(), id))
        assertNotNull(limitOf(sep, id))
        assertNull(limitOf(oct, id), "Oct 5 is now after the last EMI")
        assertIs<PennyResult.Ok<Unit>>(storeAt().save(detail.copy(lastDueMonth = YearMonth.of(2026, 12))))
        assertEquals(emi.minor, limitOf(oct, id)!!.limitMinor)
    }

    // ---- hand-set limits

    @Test fun aHandSetLimitIsOverwrittenInTheFutureButNeverInAClosedPeriod_whenAScheduleAppears() = runUnit {
        val id = newDebt(debt = null)
        val closed = addPeriod("closed", "2026-06-28", "2026-07-27")
        val future = addPeriod("future", "2026-08-28", "2026-09-27")
        handLimit("h-closed", closed, id)
        handLimit("h-current", currentId(), id)
        handLimit("h-future", future, id)
        assertIs<PennyResult.Ok<Unit>>(storeAt().save(emiInput().toDetail(id, LocalDate.parse("2026-08-11"))))
        assertEquals(100_000, limitOf(closed, id)!!.limitMinor, "closed period keeps what the user set")
        assertEquals(emi.minor, limitOf(currentId(), id)!!.limitMinor)
        assertEquals(emi.minor, limitOf(future, id)!!.limitMinor)
    }

    @Test fun aHandSetLimitOnANonDebtCategoryIsNeverTouchedByTheSync() = runUnit {
        val want = newDebt("Gadgets", null, Bucket.WANTS)
        newDebt()
        handLimit("h", currentId(), want)
        budget().prepareCurrent()
        assertEquals(100_000, limitOf(currentId(), want)!!.limitMinor)
    }

    @Test fun afterLeavingDebt_aLimitTheUserSetByHandSurvivesAndIsNeverDerivedAgain() = runUnit {
        val id = newDebt()
        assertIs<CategoryOutcome.Saved>(categories().update(id, CategoryEdit("Bike loan", "tabler:dots", Bucket.WANTS, 3, false), confirmWarning = true))
        assertNull(limitOf(currentId(), id))
        handLimit("manual", currentId(), id, 250_000)
        budget().prepareCurrent()
        assertEquals(250_000, limitOf(currentId(), id)!!.limitMinor)
    }

    /** BUG candidate: the limit write path stores a flexibility override of 5 on a Debt limit; the prompt says Debt is only ever 1. */
    @Test fun settingALimitByHandOnADebtCategory_neverStoresAFlexibilityOtherThanOne() = runUnit {
        val id = newDebt(debt = null)
        budget().saveLimit(currentId(), id, Money.rupees(1_000), null, 5)
        val stored = limitOf(currentId(), id)!!.flexibilityOverride
        assertTrue(stored == null || stored == 1, "Debt flexibility override stored as $stored")
    }

    // ---- type changes

    @Test fun renamingADebtCategoryWithoutResendingTheScheduleKeepsTheSchedule() = runUnit {
        val id = newDebt()
        assertIs<CategoryOutcome.Saved>(categories().update(id, CategoryEdit("Scooter loan", "tabler:dots", Bucket.DEBT, null, false), confirmWarning = true))
        assertNotNull(storeAt().find(id), "schedule kept")
        assertEquals(emi.minor, limitOf(currentId(), id)!!.limitMinor)
        assertEquals(1, db.categoryDao().get(id)!!.flexibility)
    }

    @Test fun leavingDebtForTheUserEditedFutureBucket_dropsTheScheduleAndTakesTheChosenFlexibility() = runUnit {
        val id = newDebt()
        assertIs<CategoryOutcome.Saved>(categories().update(id, CategoryEdit("Bike loan", "tabler:dots", Bucket.FUTURE, 2, false), confirmWarning = true))
        assertNull(storeAt().find(id))
        assertEquals(2, db.categoryDao().get(id)!!.flexibility)
        assertNull(limitOf(currentId(), id))
    }

    @Test fun debtLeftAndEnteredAgain_getsAFreshCreatedDay_soOldPaymentsDoNotShrinkTheNewDebt() = runUnit {
        val id = newDebt("Hand loan", DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(10_000), dueOn = LocalDate.parse("2026-08-20")))
        spend("old", id, "2026-08-11", 4_000_00)
        assertEquals(Money.rupees(4_000), storeAt().find(id)!!.spentSinceCreated)
        categories().update(id, CategoryEdit("Hand loan", "tabler:dots", Bucket.WANTS, 3, false), confirmWarning = true)
        val later = clockOn("2026-08-15")
        val repo = RoomCategoryRepository(db, later, ids)
        repo.update(
            id,
            CategoryEdit(
                "Hand loan",
                "tabler:dots",
                Bucket.DEBT,
                null,
                false,
                debt = DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(10_000), dueOn = LocalDate.parse("2026-08-25")),
            ),
            confirmWarning = true,
        )
        val position = storeAt(later).find(id)!!
        assertEquals(LocalDate.parse("2026-08-15"), position.detail.createdOn)
        assertEquals(Money.ZERO, position.spentSinceCreated, "the August 11 payment belonged to the old debt")
    }

    // ---- what counts as paid

    @Test fun onlyLiveIncludedMoneyOutOnOrAfterTheCreatedDayCounts() = runUnit {
        val id = newDebt("Asha", DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(20_000), dueOn = LocalDate.parse("2026-08-25")))
        spend("day-before", id, "2026-08-10", 1_000_00)
        spend("same-day", id, "2026-08-11", 2_000_00)
        spend("later", id, "2026-08-12", 3_000_00)
        spend("refund", id, "2026-08-12", 500_00, direction = "in")
        spend("excluded", id, "2026-08-12", 700_00, excluded = true)
        spend("deleted", id, "2026-08-12", 900_00, deletedAt = stamp)
        assertEquals(Money.rupees(5_000), storeAt().find(id)!!.spentSinceCreated)
    }

    @Test fun aDebtEnteredJustAfterMidnightLocal_usesTheLocalDayNotTheUtcDay() = runUnit {
        val night = Clock.fixed(Instant.parse("2026-08-11T19:00:00Z"), clock.zone) // 00:30 IST on the 12th
        val repo = RoomCategoryRepository(db, night, ids)
        val id = assertIs<CategoryOutcome.Saved>(
            repo.create(
                NewCategory(
                    "Asha",
                    "tabler:dots",
                    CategoryKind.EXPENSE,
                    Bucket.DEBT,
                    null,
                    false,
                    DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(10_000), dueOn = LocalDate.parse("2026-08-20")),
                ),
                confirmWarning = true,
            ),
        ).category.id
        assertEquals(LocalDate.parse("2026-08-12"), storeAt(night).find(id)!!.detail.createdOn)
        spend("on-the-11th", id, "2026-08-11", 1_000_00)
        spend("on-the-12th", id, "2026-08-12", 2_000_00)
        assertEquals(Money.rupees(2_000), storeAt(night).find(id)!!.spentSinceCreated)
    }

    // ---- robustness

    @Test fun aScheduleRowWithAnUnknownTypeDoesNotCrashThePeriodSync() = runUnit {
        val id = newDebt(debt = null)
        db.openHelper.writableDatabase.execSQL(
            "INSERT INTO debt_detail VALUES ('$id', 'lease', NULL, NULL, NULL, NULL, NULL, NULL, '$stamp', '$stamp', NULL, 1)",
        )
        budget().prepareCurrent()
        assertNull(limitOf(currentId(), id), "an unreadable schedule puts no limit and does not throw")
    }

    @Test fun twoDebtsAreDerivedIndependently_andArchivingOneLeavesTheOther() = runUnit {
        val a = newDebt("Bike loan")
        val b = newDebt("Phone loan", emiInput(Money.rupees(1_500), "2027-01", 20))
        assertEquals(emi.minor, limitOf(currentId(), a)!!.limitMinor)
        assertEquals(Money.rupees(1_500).minor, limitOf(currentId(), b)!!.limitMinor)
        categories().archive(a)
        assertNull(limitOf(currentId(), a))
        assertEquals(Money.rupees(1_500).minor, limitOf(currentId(), b)!!.limitMinor)
    }

    // ---- delete all

    @Test fun deleteAllDataEmptiesTheDebtTable_softDeletedRowsIncluded() = runUnit {
        val live = newDebt("Bike loan")
        val gone = newDebt("Phone loan", emiInput(Money.rupees(1_500), "2027-01", 20))
        storeAt().remove(gone)
        assertEquals(2, rowCount())
        assertNotNull(db.debtDao().find(live))
        RoomOnboardingRepository(db, clock).deleteAllData()
        assertEquals(0, rowCount(), "debt_detail is empty after delete all")
        assertEquals(0, db.budgetLimitDao().forPeriod(currentIdOrNull() ?: "none").size)
    }

    private fun rowCount(): Int = db.openHelper.writableDatabase.query("SELECT COUNT(*) FROM debt_detail").use {
        it.moveToFirst()
        it.getInt(0)
    }

    private suspend fun currentIdOrNull() = db.budgetPeriodDao().covering("2026-08-11")?.id
}
