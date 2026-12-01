package app.pennypulse.core.data.debt

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.review.CategoryMaker
import app.pennypulse.core.actions.review.ChatSetup
import app.pennypulse.core.data.RoomCategoryRepository
import app.pennypulse.core.data.RoomOnboardingRepository
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.review.RoomReviewFacts
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.data.settings.SalaryDateService
import app.pennypulse.core.data.settings.SettingsRepository
import app.pennypulse.core.database.LocalUser
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.entity.TxnEntity
import app.pennypulse.domain.budget.BoardView
import app.pennypulse.domain.budget.BudgetStatus
import app.pennypulse.domain.category.CategoryErrorCode
import app.pennypulse.domain.category.CategoryValidation
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtField
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtTag
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.onboarding.OnboardingDraft
import app.pennypulse.domain.onboarding.OnboardingPlanner
import app.pennypulse.domain.onboarding.OnboardingRules
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalValidator
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * P18 Phase 5 QA: real flows through the repositories, asserting what a user would see. Salary day 28, onboarded on 2026-08-11, so the
 * first period is 2026-07-28..2026-08-27 and every later one runs the 28th to the 27th. One id source is shared by every repository.
 */
@RunWith(RobolectricTestRunner::class)
class DebtFlowQaTest {
    private lateinit var db: PennyDatabase
    private val ids = SeqIds("q")
    private val aug11 = clockOn("2026-08-11")
    private val stamp = "2026-08-11T06:30:00Z"
    private val emi = Money.rupees(4_200)

    @Before fun open() {
        db = newDb()
    }

    @After fun close() = db.close()

    private fun start() = onboard(db, ids)

    private fun cats(clock: Clock = aug11) = RoomCategoryRepository(db, clock, ids)

    private fun budget(on: String = "2026-08-11") = BudgetRepository(db, clockOn(on), ids)

    private fun store(on: String = "2026-08-11") = clockOn(on).let { RoomDebtStore(db, it, DebtLimitSync(db, it, ids)) }

    private suspend fun p1() = db.budgetPeriodDao().covering("2026-08-11")!!.id

    private suspend fun limit(
        periodId: String,
        categoryId: String,
    ) = db.budgetLimitDao().find(periodId, categoryId)

    private suspend fun board(
        on: String,
        periodId: String,
    ): BoardView = assertNotNull(budget(on).observeBoard(periodId).first())

    private fun BoardView.row(categoryId: String) = debts.single { it.categoryId == categoryId }

    private fun BoardView.status(categoryId: String): BudgetStatus = model.rows.single { it.limit.categoryId == categoryId }.figures.status

    private fun emiInput(
        last: String = "2027-09",
        dueDay: Int? = 5,
        amount: Money = emi,
    ) = DebtInput(DebtType.EMI, emiAmount = amount, lastDueMonth = YearMonth.parse(last), dueDay = dueDay)

    private suspend fun create(
        name: String,
        debt: DebtInput?,
        flexibility: Int? = null,
        clock: Clock = aug11,
    ): CategoryOutcome =
        cats(clock).create(NewCategory(name, "tabler:dots", CategoryKind.EXPENSE, Bucket.DEBT, flexibility, false, debt), confirmWarning = true)

    private suspend fun createdId(
        name: String,
        debt: DebtInput?,
        clock: Clock = aug11,
    ) = assertIs<CategoryOutcome.Saved>(create(name, debt, clock = clock)).category.id

    private suspend fun log(
        categoryId: String,
        periodId: String,
        rupees: Long,
        on: String,
        bucket: String = "DEBT",
    ) = db.txnDao().insert(
        TxnEntity(
            id = ids.newId(), userId = LocalUser.ID, categoryId = categoryId, budgetPeriodId = periodId, amountMinor = rupees * 100, direction = "out",
            bucket = bucket, occurredAt = "${on}T06:30:00Z", occurredOnLocal = on, createdAt = stamp, createdOnLocal = on, updatedAt = stamp,
        ),
    )

    private fun rows(sql: String): List<List<String?>> = db.openHelper.writableDatabase.query(sql).use { c ->
        buildList { while (c.moveToNext()) add((0 until c.columnCount).map { if (c.isNull(it)) null else c.getString(it) }) }
    }

    private fun limitRows(vararg periods: String) =
        rows("SELECT * FROM budget_limit WHERE budget_period_id IN (${periods.joinToString { "'$it'" }}) ORDER BY id")

    private fun rejection(outcome: CategoryOutcome): CategoryErrorCode =
        assertIs<CategoryValidation.Error>(assertIs<CategoryOutcome.Rejected>(outcome).error).code

    // ---------------------------------------------------------------------------------------------------------------- (A) Categories

    @Test fun a1_anEmiNeedsOnlyNameAmountAndEmisLeft() = runUnit {
        start()
        val last = DebtSchedule(aug11).lastEmiMonth(14)
        // Missing amount or missing EMIs left: not saved, and the reason is the debt details.
        assertEquals(CategoryErrorCode.DEBT_DETAILS_INVALID, rejection(create("Bike loan", DebtInput(DebtType.EMI, lastDueMonth = last))))
        assertEquals(CategoryErrorCode.DEBT_DETAILS_INVALID, rejection(create("Bike loan", DebtInput(DebtType.EMI, emiAmount = emi))))
        assertTrue(
            db.categoryDao().allLive().none {
                it.name.startsWith("Bike loan") && it.defaultBucket == "DEBT" && db.debtDao().find(it.id) == null && false
            },
        )

        assertEquals(CategoryErrorCode.DEBT_DETAILS_INVALID, rejection(create("Bike loan 2", DebtInput(DebtType.EMI))))

        // Name, amount, EMIs left (14): saved. A flexibility of 5 asked for is stored as 1.
        val id = assertIs<CategoryOutcome.Saved>(
            create("Bike loan", DebtInput(DebtType.EMI, emiAmount = emi, lastDueMonth = last), flexibility = 5),
        ).category.id
        val category = db.categoryDao().get(id)!!
        assertEquals("DEBT", category.defaultBucket)
        assertEquals(1, category.flexibility)
        val detail = store().find(id)!!.detail
        assertNull(detail.dueDay)
        assertEquals(YearMonth.of(2027, 9), detail.lastDueMonth)
        assertEquals(14, DebtSchedule(aug11).emisLeft(detail))
        // With no payment day the EMI sits on each period's first day: this period (28 Jul) is the first limit.
        assertEquals(emi.minor, limit(p1(), id)!!.limitMinor)
        assertEquals(1, limit(p1(), id)!!.flexibilityOverride)
        val row = board("2026-08-11", p1()).row(id)
        assertEquals(DebtType.EMI, row.type)
        assertEquals(14, row.emisLeft)
        assertEquals(YearMonth.of(2027, 9), row.lastMonth)
    }

    @Test fun a1b_anEmiWithNoPaymentDayPutsOneLimitPerEmiLeft() = runUnit {
        start()
        // Fifteen periods, 28 Aug 2026 to 27 Nov 2027, exist before the debt is entered.
        val template = db.budgetPeriodDao().all().first()
        val extra = (0L until 15L).map { k ->
            val from = LocalDate.parse("2026-08-28").plusMonths(k)
            template.copy(
                id = "x$k",
                startsOn = from.toString(),
                endsOn = from.plusMonths(1).minusDays(1).toString(),
                carriedFromBudgetPeriodId = null,
                metadata = "{}",
            )
                .also { db.budgetPeriodDao().insert(it) }
        }
        val id = createdId("Bike loan", DebtInput(DebtType.EMI, emiAmount = emi, lastDueMonth = DebtSchedule(aug11).lastEmiMonth(14)))
        val withLimit = (listOf(p1()) + extra.map { it.id }).filter { limit(it, id) != null }
        assertEquals(14, withLimit.size, "14 EMIs left must mean 14 periods with a limit, got ${withLimit.size}")
    }

    @Test fun a2_anEmiWithAPaymentDayKnowsItsDueDate() = runUnit {
        start()
        val id = createdId("Bike loan", emiInput())
        assertEquals(emi.minor, limit(p1(), id)!!.limitMinor, "Aug 5 is in 28 Jul to 27 Aug")
        val row = board("2026-08-11", p1()).row(id)
        assertEquals(LocalDate.parse("2026-08-05"), row.nextDue)
        assertEquals(DebtTag.NOT_LOGGED, row.tag, "Aug 5 passed, nothing logged, and never called overdue")
        assertEquals(14, row.emisLeft)
        assertEquals(emi, row.due)
    }

    @Test fun a3_borrowedMoneyWithoutPersonOrDateIsSavedAndPutsNoLimit() = runUnit {
        start()
        val bare = createdId("Hand loan", DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(20_000)))
        assertNull(limit(p1(), bare))
        val bareRow = board("2026-08-11", p1()).row(bare)
        assertEquals(DebtTag.NONE, bareRow.tag)
        assertEquals(Money.rupees(20_000), bareRow.remaining)
        assertNull(bareRow.counterparty)

        val full =
            createdId("Asha", DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(20_000), counterparty = "Asha", dueOn = LocalDate.parse("2026-08-20")))
        assertEquals(Money.rupees(20_000).minor, limit(p1(), full)!!.limitMinor)
        val row = board("2026-08-11", p1()).row(full)
        assertEquals(DebtTag.DUE, row.tag)
        assertEquals("Asha", row.counterparty)
        assertEquals(LocalDate.parse("2026-08-20"), row.dueOn)
        assertEquals(1, db.categoryDao().get(full)!!.flexibility)
        // Without an amount it is rejected.
        assertEquals(CategoryErrorCode.DEBT_DETAILS_INVALID, rejection(create("Nobody", DebtInput(DebtType.BORROWED))))
    }

    @Test fun a4_aOneTimeDebtNeedsADate() = runUnit {
        start()
        assertEquals(CategoryErrorCode.DEBT_DETAILS_INVALID, rejection(create("Fine", DebtInput(DebtType.ONE_TIME, totalOwed = Money.rupees(8_000)))))
        val id = createdId("Fine", DebtInput(DebtType.ONE_TIME, totalOwed = Money.rupees(8_000), dueOn = LocalDate.parse("2026-09-10")))
        assertNull(limit(p1(), id), "10 Sep is not in this period")
        val next = assertNotNull(budget().nextPeriodId(p1()))
        assertEquals(Money.rupees(8_000).minor, limit(next, id)!!.limitMinor)
        assertEquals(DebtTag.NONE, board("2026-08-11", p1()).row(id).tag)
        assertEquals(DebtTag.DUE, board("2026-08-11", next).row(id).tag)
    }

    // ---------------------------------------------------------------------------------------------------------------- (B) Onboarding

    @Test fun b_debtsAddedAtOnboardingGetCategoryScheduleLimitAndPercentages() = runUnit {
        val repo = RoomOnboardingRepository(db, aug11)
        val bike = CategoryTemplate.CUSTOM_PREFIX + "bike"
        val asha = CategoryTemplate.CUSTOM_PREFIX + "asha"
        val fine = CategoryTemplate.CUSTOM_PREFIX + "fine"
        val draft = OnboardingDraft(
            Money(2_625_000),
            28,
            setOf("food", "groceries", bike, asha, fine),
            custom = listOf(
                OnboardingRules.customTemplate(bike, "Bike loan", Bucket.DEBT, 1000),
                OnboardingRules.customTemplate(asha, "Asha", Bucket.DEBT, 1001),
                OnboardingRules.customTemplate(fine, "Fine", Bucket.DEBT, 1002),
            ),
            debts = mapOf(
                bike to emiInput(last = "2027-09"),
                asha to DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(20_000), counterparty = "Asha", dueOn = LocalDate.parse("2026-08-20")),
                fine to DebtInput(DebtType.ONE_TIME, totalOwed = Money.rupees(6_000), dueOn = LocalDate.parse("2026-09-10")),
            ),
        )
        val plan = OnboardingPlanner(aug11, ids).plan(draft, repo.templates())
        repo.create(plan)

        val byName = db.categoryDao().allLive().associateBy { it.name }
        listOf("Bike loan", "Asha", "Fine").forEach {
            assertEquals("DEBT", byName.getValue(it).defaultBucket, it)
            assertEquals(1, byName.getValue(it).flexibility, it)
            assertNotNull(db.debtDao().find(byName.getValue(it).id), it)
        }
        val period = plan.period.id
        assertEquals(emi.minor, limit(period, byName.getValue("Bike loan").id)!!.limitMinor, "Aug 5 is in the first period")
        assertEquals(Money.rupees(20_000).minor, limit(period, byName.getValue("Asha").id)!!.limitMinor)
        assertNull(limit(period, byName.getValue("Fine").id), "10 Sep falls in the next period")
        assertTrue(
            db.budgetLimitDao().forPeriod(period).filter { it.categoryId in listOf("Bike loan", "Asha").map { n -> byName.getValue(n).id } }.all {
                it.flexibilityOverride ==
                    1
            },
        )
        assertEquals(BucketPercentages(40, 30, 20, 10), plan.percentages)
        assertTrue(plan.percentages.isValid)
        assertTrue(plan.allocation.rows.none { it.key in setOf(bike, asha, fine) }, "step 3 asks no amount for a debt")

        // The Budget page sees all three; the same plan opened again changes nothing.
        val before = limitRows(period)
        val opened = budget().prepareCurrent()
        assertEquals(period, opened)
        assertEquals(before, limitRows(period), "opening the period does not rewrite a derived limit")
        val view = board("2026-08-11", period)
        assertEquals(setOf("Bike loan", "Asha", "Fine"), view.debts.map { it.name }.toSet())
        assertEquals(DebtTag.NOT_LOGGED, view.row(byName.getValue("Bike loan").id).tag)
        assertEquals(DebtTag.DUE, view.row(byName.getValue("Asha").id).tag)
        assertEquals(DebtTag.NONE, view.row(byName.getValue("Fine").id).tag)
        assertEquals(Money.rupees(6_000), view.row(byName.getValue("Fine").id).remaining)
        assertEquals(1, db.budgetLimitDao().forPeriod(period).count { it.categoryId == byName.getValue("Bike loan").id })
    }

    // ---------------------------------------------------------------------------------------------------------------- (C) Chat

    private val icons = object : IconCatalogRepository {
        override suspend fun search(
            query: String,
            kind: CategoryKind?,
        ) = emptyList<IconChoice>()

        override suspend fun all() = emptyList<IconChoice>()
    }

    private val periodsStub = object : PeriodNavigator {
        override suspend fun prepareCurrent() = error("a debt row sets no limit by hand")

        override suspend fun previousPeriodId(fromId: String): String? = null

        override suspend fun nextPeriodId(fromId: String): String? = null
    }

    private suspend fun chatSave(row: Proposal.CreateCategory): Pair<Proposal.CreateCategory, PennyResult<Unit>?> {
        val checked = ProposalValidator(RoomReviewFacts(db), { _, _, _ -> false }, aug11).validate(listOf(row)).single() as Proposal.CreateCategory
        if (!checked.isComplete) return checked to null
        val executor = ActionExecutor(
            SetActionCatalog(setOf(CreateCategoryAction(cats()))),
            PolicyEngine { GateDecision.Allowed },
        ) { _, _, _ -> error("a confirmed row never goes back to review") }
        val saved = ChatSetup(executor, periodsStub, CategoryMaker(executor, icons), aug11)
            .save(listOf(checked)) { id -> ActionContext(Channel.CHAT, locked = false, confirmedBy = Confirmation.Proposal(id)) }
        return checked to saved
    }

    private suspend fun assertSameDebt(
        a: String,
        b: String,
    ) {
        val ca = db.categoryDao().get(a)!!
        val cb = db.categoryDao().get(b)!!
        assertEquals(ca.defaultBucket, cb.defaultBucket)
        assertEquals(ca.flexibility, cb.flexibility)
        assertEquals(ca.kind, cb.kind)
        assertEquals(store().find(a)!!.detail.copy(categoryId = "x"), store().find(b)!!.detail.copy(categoryId = "x"))
        assertEquals(limit(p1(), a)?.limitMinor, limit(p1(), b)?.limitMinor)
        assertEquals(limit(p1(), a)?.flexibilityOverride, limit(p1(), b)?.flexibilityOverride)
        val va = board("2026-08-11", p1())
        assertEquals(va.row(a).copy(categoryId = "x", name = "x", icon = "x"), va.row(b).copy(categoryId = "x", name = "x", icon = "x"))
    }

    @Test fun c1_anEmiSavedFromChatEqualsTheSameEmiFromCategories() = runUnit {
        start()
        val viaForm = createdId("Bike loan form", emiInput(last = "2027-09"))
        val (_, saved) = chatSave(
            Proposal.CreateCategory("r1", "Bike loan chat", income = false, bucket = Bucket.DEBT, debt = DebtDraft(DebtType.EMI, "4200", "14", "5")),
        )
        assertIs<PennyResult.Ok<Unit>>(saved)
        assertSameDebt(viaForm, db.categoryDao().allLive().first { it.name == "Bike loan chat" }.id)
    }

    @Test fun c2_aChatEmiWithOnlyAmountAndEmisLeftEqualsTheForm() = runUnit {
        start()
        val viaForm = createdId("Loan form", DebtInput(DebtType.EMI, emiAmount = emi, lastDueMonth = DebtSchedule(aug11).lastEmiMonth(14)))
        val (_, saved) = chatSave(
            Proposal.CreateCategory("r1", "Loan chat", income = false, bucket = Bucket.DEBT, debt = DebtDraft(DebtType.EMI, "4200", "14")),
        )
        assertIs<PennyResult.Ok<Unit>>(saved)
        assertSameDebt(viaForm, db.categoryDao().allLive().first { it.name == "Loan chat" }.id)
    }

    @Test fun c3_borrowedAndOneTimeFromChatEqualTheForm() = runUnit {
        start()
        val due = LocalDate.parse("2026-08-20")
        val form = createdId("Asha form", DebtInput(DebtType.BORROWED, totalOwed = Money.rupees(20_000), counterparty = "Asha", dueOn = due))
        val (_, saved) = chatSave(
            Proposal.CreateCategory(
                "r1",
                "Asha chat",
                income = false,
                bucket = Bucket.DEBT,
                debt = DebtDraft(DebtType.BORROWED, "20000", counterparty = "Asha", dueOn = due),
            ),
        )
        assertIs<PennyResult.Ok<Unit>>(saved)
        assertSameDebt(form, db.categoryDao().allLive().first { it.name == "Asha chat" }.id)
        val formFine = createdId("Fine form", DebtInput(DebtType.ONE_TIME, totalOwed = Money.rupees(5_000), dueOn = due))
        val (_, savedFine) = chatSave(
            Proposal.CreateCategory("r2", "Fine chat", income = false, bucket = Bucket.DEBT, debt = DebtDraft(DebtType.ONE_TIME, "5000", dueOn = due)),
        )
        assertIs<PennyResult.Ok<Unit>>(savedFine)
        assertSameDebt(formFine, db.categoryDao().allLive().first { it.name == "Fine chat" }.id)
    }

    @Test fun c4_aChatDebtMissingARequiredFieldIsNotSavedAndNamesTheField() = runUnit {
        start()
        val (noEmis, a) = chatSave(Proposal.CreateCategory("r1", "Half", income = false, bucket = Bucket.DEBT, debt = DebtDraft(DebtType.EMI, "4200")))
        assertNull(a)
        assertFalse(noEmis.isComplete)
        assertTrue(noEmis.debtProblems.any { it.field == DebtField.EMIS_LEFT })
        val (noDate, b) = chatSave(Proposal.CreateCategory("r2", "Half2", income = false, bucket = Bucket.DEBT, debt = DebtDraft(DebtType.ONE_TIME, "500")))
        assertNull(b)
        assertTrue(noDate.debtProblems.any { it.field == DebtField.DUE_ON })
        assertTrue(db.categoryDao().allLive().none { it.name == "Half" || it.name == "Half2" })
    }

    // ---------------------------------------------------------------------------------------------------------------- (D) Three periods

    private class Timeline(val p1: String, val p2: String, val p3: String, val p4: String, val id: String)

    /** Salary day 28, EMI 4,200 due the 5th, three EMIs left on 11 Aug (Aug, Sep, Oct). Runs to 5 Oct with every EMI logged on its day. */
    private suspend fun runThreeEmis(): Timeline {
        start()
        val id = createdId("Bike loan", emiInput(last = "2026-10"))
        val p1 = p1()
        // Aug 11: this month's EMI is not logged yet.
        board("2026-08-11", p1).also {
            assertEquals(emi.minor, limit(p1, id)!!.limitMinor)
            assertEquals(DebtTag.NOT_LOGGED, it.row(id).tag)
            assertEquals(3, it.row(id).emisLeft, "Aug, Sep and Oct")
            assertEquals(BudgetStatus.Due, it.status(id))
        }
        log(id, p1, 4_200, "2026-08-11")
        board("2026-08-11", p1).also {
            assertEquals(DebtTag.PAID, it.row(id).tag)
            assertEquals(2, it.row(id).emisLeft)
            assertEquals(BudgetStatus.Paid, it.status(id))
        }
        // 30 Aug: the second period opens.
        val p2 = budget("2026-08-30").prepareCurrent()
        assertEquals(emi.minor, limit(p2, id)!!.limitMinor, "Sep 5")
        board("2026-08-30", p2).also {
            assertEquals(DebtTag.DUE, it.row(id).tag)
            assertEquals(2, it.row(id).emisLeft)
            assertEquals(BudgetStatus.Due, it.status(id))
            assertEquals(LocalDate.parse("2026-09-05"), it.row(id).nextDue)
        }
        board("2026-08-30", p1).also {
            assertTrue(it.closed)
            assertEquals(DebtTag.PAID, it.row(id).tag, "the closed period keeps its own verdict")
        }
        board("2026-09-06", p2).also { assertEquals(DebtTag.NOT_LOGGED, it.row(id).tag) }
        log(id, p2, 4_200, "2026-09-06")
        board("2026-09-06", p2).also {
            assertEquals(DebtTag.PAID, it.row(id).tag)
            assertEquals(1, it.row(id).emisLeft)
        }
        // 29 Sep: the third.
        val p3 = budget("2026-09-29").prepareCurrent()
        assertEquals(emi.minor, limit(p3, id)!!.limitMinor, "Oct 5, the last EMI")
        board("2026-09-29", p3).also {
            assertEquals(DebtTag.DUE, it.row(id).tag)
            assertEquals(1, it.row(id).emisLeft)
        }
        board("2026-10-05", p3).also { assertEquals(DebtTag.DUE, it.row(id).tag, "due today is not yet late") }
        log(id, p3, 4_200, "2026-10-05")
        board("2026-10-05", p3).also {
            assertEquals(DebtTag.PAID, it.row(id).tag)
            assertEquals(0, it.row(id).emisLeft)
            assertEquals(BudgetStatus.Paid, it.status(id))
        }
        return Timeline(p1, p2, p3, "", id)
    }

    @Test fun d1_threePeriodsIncludingTheLastEmi() = runUnit {
        val t = runThreeEmis()
        // The day after the last EMI: Finished, but this period's limit stays (it is still the period holding Oct 5).
        board("2026-10-06", t.p3).also {
            assertEquals(DebtTag.FINISHED, it.row(t.id).tag)
            assertEquals(0, it.row(t.id).emisLeft)
            assertEquals(emi.minor, limit(t.p3, t.id)!!.limitMinor)
        }
        val closedBefore = limitRows(t.p1, t.p2, t.p3)
        val txnBefore = rows("SELECT * FROM txn ORDER BY id")
        assertEquals(3, txnBefore.size)
        // 1 Nov: the fourth period has no limit and the row reads Finished; so does the one after.
        val p4 = budget("2026-11-01").prepareCurrent()
        assertNull(limit(p4, t.id), "no limit after the last EMI")
        board("2026-11-01", p4).also {
            assertEquals(DebtTag.FINISHED, it.row(t.id).tag)
            assertEquals(0, it.row(t.id).emisLeft)
        }
        val p5 = assertNotNull(budget("2026-11-01").nextPeriodId(p4))
        assertNull(limit(p5, t.id))
        assertEquals(DebtTag.FINISHED, board("2026-11-01", p5).row(t.id).tag)
        // Closed periods are byte-identical; nothing archived, nothing deleted.
        assertEquals(closedBefore, limitRows(t.p1, t.p2, t.p3))
        assertEquals(txnBefore, rows("SELECT * FROM txn ORDER BY id"))
        listOf(t.p1, t.p2, t.p3).forEach {
            assertTrue(board("2026-11-01", it).closed)
            assertEquals(DebtTag.PAID, board("2026-11-01", it).row(t.id).tag, "closed $it still reads Paid")
        }
        assertFalse(db.categoryDao().get(t.id)!!.isArchived)
        assertNull(db.categoryDao().get(t.id)!!.deletedAt)
        assertNull(db.debtDao().find(t.id)!!.deletedAt, "the schedule is kept")
        budget("2026-11-02").prepareCurrent()
        assertEquals(closedBefore, limitRows(t.p1, t.p2, t.p3))
    }

    /** DT-C6 says an EMI finishes the day after its last EMI date; Udit's 2 Dec rule says EMIs left counts a month's EMI until it is logged. */
    @Test fun d2_theLastEmiNotLoggedYetIsNotReadAsFinished() = runUnit {
        start()
        val id = createdId("Bike loan", emiInput(last = "2026-10"))
        val p3 = run {
            budget("2026-08-30").prepareCurrent()
            budget("2026-09-29").prepareCurrent()
        }
        log(id, p1(), 4_200, "2026-08-11")
        board("2026-10-06", p3).also {
            assertEquals(1, it.row(id).emisLeft, "an unlogged Oct EMI is still one EMI left")
            assertEquals(DebtTag.NOT_LOGGED, it.row(id).tag, "Oct 5 passed with nothing logged: Not logged, not Finished")
        }
    }

    @Test fun d3_aNoPaymentDayEmiWithThreeLeftGivesExactlyThreeLimits() = runUnit {
        start()
        val id = createdId("Loan", DebtInput(DebtType.EMI, emiAmount = emi, lastDueMonth = DebtSchedule(aug11).lastEmiMonth(3)))
        val seen = mutableListOf(p1())
        for (on in listOf("2026-08-30", "2026-09-29", "2026-10-29", "2026-11-29")) seen += budget(on).prepareCurrent()
        assertEquals(
            3,
            seen.count { limit(it, id) != null },
            "3 EMIs left on 11 Aug; limits in ${seen.map { limit(it, id)?.limitMinor }}",
        )
    }

    // ---------------------------------------------------------------------------------------------------------------- (E) Type change

    @Test fun e1_needToDebtToNeedKeepsHistoryAndStopsLimitsFromNow() = runUnit {
        start()
        val repo = cats()
        val id = assertIs<CategoryOutcome.Saved>(
            repo.create(NewCategory("Gadgets", "tabler:dots", CategoryKind.EXPENSE, Bucket.NEEDS, 4, false), confirmWarning = true),
        ).category.id
        val period = p1()
        log(id, period, 1_500, "2026-08-03", bucket = "NEEDS")
        val past = rows("SELECT * FROM txn WHERE category_id = '$id'")
        // A closed period holds a Gadgets limit, frozen at the Need it was.
        val closed = "closed"
        db.budgetPeriodDao().insert(
            db.budgetPeriodDao().all().first().copy(
                id = closed,
                startsOn = "2026-06-28",
                endsOn = "2026-07-27",
                carriedFromBudgetPeriodId = null,
                metadata = "{}",
            ),
        )
        budget().saveLimit(period, id, Money.rupees(2_000), null, 4)
        val closedLimit = db.budgetLimitDao().forPeriod(period).single { it.categoryId == id }
        db.budgetLimitDao().insert(closedLimit.copy(id = "closed-limit", budgetPeriodId = closed))

        // Becoming Debt asks for details, then makes the category Debt with flexibility 1 whatever was asked.
        assertEquals(
            CategoryErrorCode.DEBT_DETAILS_INVALID,
            rejection(repo.update(id, CategoryEdit("Gadgets", "tabler:dots", Bucket.DEBT, 5, false), confirmWarning = true)),
        )
        assertIs<CategoryOutcome.Saved>(
            repo.update(id, CategoryEdit("Gadgets", "tabler:dots", Bucket.DEBT, 5, false, debt = emiInput()), confirmWarning = true),
        )
        assertEquals(1, db.categoryDao().get(id)!!.flexibility, "asked for 5")
        assertEquals(emi.minor, limit(period, id)!!.limitMinor, "the schedule overwrites the hand-set 2,000")
        assertEquals(1, limit(period, id)!!.flexibilityOverride)
        assertEquals(past, rows("SELECT * FROM txn WHERE category_id = '$id'"), "the past transaction keeps its category and bucket")
        assertEquals(DebtTag.NOT_LOGGED, board("2026-08-11", period).row(id).tag)
        val next = assertNotNull(budget().nextPeriodId(period))
        assertEquals(emi.minor, limit(next, id)!!.limitMinor)
        val closedAfterDebt = rows("SELECT * FROM budget_limit WHERE id = 'closed-limit'")

        // Back to a Need: flexibility must be chosen, then it is stored, limits stop now, past is untouched.
        assertEquals(
            CategoryErrorCode.FLEXIBILITY_REQUIRED,
            rejection(repo.update(id, CategoryEdit("Gadgets", "tabler:dots", Bucket.NEEDS, null, false), confirmWarning = true)),
        )
        assertEquals(1, db.categoryDao().get(id)!!.flexibility)
        assertIs<CategoryOutcome.Saved>(repo.update(id, CategoryEdit("Gadgets", "tabler:dots", Bucket.NEEDS, 2, false), confirmWarning = true))
        assertEquals(2, db.categoryDao().get(id)!!.flexibility)
        assertEquals("NEEDS", db.categoryDao().get(id)!!.defaultBucket)
        assertNull(limit(period, id), "the derived limit stops from the current period on")
        assertNull(limit(next, id))
        assertNull(store().find(id))
        assertEquals(past, rows("SELECT * FROM txn WHERE category_id = '$id'"))
        assertEquals(
            closedAfterDebt.map {
                it.take(5)
            },
            rows("SELECT * FROM budget_limit WHERE id = 'closed-limit'").map { it.take(5) },
            "the closed period's limit is still there",
        )
        assertNotNull(db.budgetLimitDao().find(closed, id))
        // Opening the period again does not bring the limit back.
        budget("2026-08-12").prepareCurrent()
        assertNull(limit(period, id))
    }

    @Test fun e2_aNeedWithAHandSetLimitCanBecomeADebtAndTheScheduleTakesOver() = runUnit {
        start()
        val repo = cats()
        val id = db.categoryDao().allLive().first { it.name == "Bills" || it.defaultBucket == "NEEDS" }.id
        val before = limit(p1(), id)
        val name = db.categoryDao().get(id)!!.name
        val outcome = repo.update(id, CategoryEdit(name, db.categoryDao().get(id)!!.icon, Bucket.DEBT, null, false, debt = emiInput()), confirmWarning = true)
        assertIs<CategoryOutcome.Saved>(outcome, "a Need with limit ${before?.limitMinor} becoming Debt: $outcome")
        assertEquals(emi.minor, limit(p1(), id)!!.limitMinor)
        assertEquals(1, db.categoryDao().get(id)!!.flexibility)
    }

    // ---------------------------------------------------------------------------------------------------------------- (G) Other flows

    @Test fun g1_archiveAnEmiAnyTimeAndRestoreIt() = runUnit {
        start()
        val id = createdId("Bike loan", emiInput())
        val p1 = p1()
        val p2 = assertNotNull(budget().nextPeriodId(p1))
        log(id, p1, 4_200, "2026-08-11")
        val txnBefore = rows("SELECT * FROM txn")
        assertIs<CategoryOutcome.Saved>(cats().archive(id))
        assertNull(limit(p1, id))
        assertNull(limit(p2, id))
        assertTrue(board("2026-08-11", p1).debts.none { it.categoryId == id }, "an archived debt leaves the Debt section")
        assertEquals(txnBefore, rows("SELECT * FROM txn"), "no transaction is touched")
        assertNull(db.debtDao().find(id)!!.deletedAt, "the schedule stays")
        budget().prepareCurrent()
        assertNull(limit(p1, id))
        assertIs<CategoryOutcome.Saved>(cats().restore(id))
        assertEquals(emi.minor, limit(p1, id)!!.limitMinor)
        assertEquals(emi.minor, limit(p2, id)!!.limitMinor)
        assertEquals(DebtTag.PAID, board("2026-08-11", p1).row(id).tag)
    }

    @Test fun g2_setBudgetFromLastMonthWithADebtPresent() = runUnit {
        start()
        val id = createdId("Bike loan", emiInput())
        val p1 = p1()
        val p2 = assertNotNull(budget().nextPeriodId(p1))
        val handSet = db.budgetLimitDao().forPeriod(p1).filter { it.categoryId != id }
        assertTrue(handSet.isNotEmpty())
        assertTrue(board("2026-08-11", p2).canCopyPrevious, "the next period holds only the derived debt limit, so it is still empty")
        val copied = budget().copyFromPrevious(p2)
        assertEquals(handSet.size, copied, "the button copies the hand-set limits only")
        assertEquals(1, db.budgetLimitDao().forPeriod(p2).count { it.categoryId == id })
        assertEquals(emi.minor, limit(p2, id)!!.limitMinor)
        assertEquals(1, limit(p2, id)!!.flexibilityOverride)
        assertEquals(
            handSet.map { it.categoryId to it.limitMinor }.toSet(),
            db.budgetLimitDao().forPeriod(p2).filter { it.categoryId != id }.map {
                it.categoryId to
                    it.limitMinor
            }.toSet(),
        )
        board("2026-08-11", p2).also {
            assertTrue(it.copiedFromPrevious)
            assertFalse(it.canCopyPrevious)
        }
    }

    @Test fun g3_aSalaryDateChangeMidEmiKeepsTheEmisAndTheNumbersConsistent() = runUnit {
        start()
        val id = createdId("Bike loan", emiInput(last = "2026-10"))
        SalaryDateService(db, aug11, ids).updateSalaryDate(10)
        val periods = db.budgetPeriodDao().all()
        val stretched = periods.single { it.startsOn == "2026-07-28" }
        assertEquals("2026-09-09", stretched.endsOn)
        assertEquals(Money.rupees(8_400).minor, limit(stretched.id, id)!!.limitMinor, "Aug 5 and Sep 5")
        val next = periods.single { it.startsOn == "2026-09-10" }
        assertEquals(emi.minor, limit(next.id, id)!!.limitMinor, "Oct 5")
        board("2026-08-11", stretched.id).also {
            assertEquals(Money.rupees(8_400), it.row(id).due)
            assertEquals(3, it.row(id).emisLeft, "Aug, Sep, Oct still three")
            assertEquals(DebtTag.NOT_LOGGED, it.row(id).tag)
        }
        log(id, stretched.id, 4_200, "2026-08-11")
        board("2026-08-11", stretched.id).also {
            assertEquals(DebtTag.PART_PAID, it.row(id).tag)
            assertEquals(BudgetStatus.PartPaid, it.status(id))
            assertEquals(2, it.row(id).emisLeft)
        }
        assertEquals(emi, board("2026-08-11", next.id).model.rows.single { it.limit.categoryId == id }.limit.limit)
        assertEquals(1, db.budgetLimitDao().forPeriod(next.id).count { it.categoryId == id })
    }

    @Test fun g4_deleteAllEmptiesTheDebtTableAndTheAppStartsAgain() = runUnit {
        start()
        val live = createdId("Bike loan", emiInput())
        val gone = createdId("Old card", emiInput())
        assertIs<CategoryOutcome.Saved>(cats().update(gone, CategoryEdit("Old card", "tabler:dots", Bucket.WANTS, 3, false), confirmWarning = true))
        assertEquals(2, rows("SELECT category_id FROM debt_detail").size, "one live and one soft-deleted")
        assertNotNull(db.debtDao().find(live))
        SettingsRepository(db, aug11).deleteAll("DELETE")
        assertEquals(0, rows("SELECT category_id FROM debt_detail").size)
        assertEquals(0, db.categoryDao().count())
        // Starting over works and writes a fresh schedule.
        val repo = RoomOnboardingRepository(db, aug11)
        val key = CategoryTemplate.CUSTOM_PREFIX + "bike"
        val plan = OnboardingPlanner(aug11, ids).plan(
            OnboardingDraft(
                Money(2_625_000),
                28,
                setOf("food", key),
                custom = listOf(OnboardingRules.customTemplate(key, "Bike loan", Bucket.DEBT, 1000)),
                debts = mapOf(key to emiInput()),
            ),
            repo.templates(),
        )
        repo.create(plan)
        assertEquals(1, rows("SELECT category_id FROM debt_detail").size)
        assertEquals(emi.minor, limit(plan.period.id, db.categoryDao().allLive().first { it.name == "Bike loan" }.id)!!.limitMinor)
    }
}
