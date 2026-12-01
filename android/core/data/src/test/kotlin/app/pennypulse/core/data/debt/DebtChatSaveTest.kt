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
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.data.clockOn
import app.pennypulse.core.data.newDb
import app.pennypulse.core.data.onboard
import app.pennypulse.core.data.review.RoomReviewFacts
import app.pennypulse.core.data.runUnit
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.debt.DebtDraft
import app.pennypulse.domain.debt.DebtType
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IconChoice
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalValidator
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * P18 Phase 4 (DT-C11): "bike loan 4200 a month 14 left" saved from the review form makes the category, its debt_detail and the derived
 * limit, through the existing `create_category` action, on the in-memory database. 2026-08-11, salary day 28: this period ends 2026-08-27.
 */
@RunWith(RobolectricTestRunner::class)
class DebtChatSaveTest {
    private lateinit var db: PennyDatabase
    private val clock = clockOn("2026-08-11")
    private val ids = SeqIds("t")

    @Before fun open() {
        db = newDb()
        onboard(db)
    }

    @After fun close() = db.close()

    private val icons = object : IconCatalogRepository {
        override suspend fun search(query: String, kind: CategoryKind?) = emptyList<IconChoice>()

        override suspend fun all() = emptyList<IconChoice>()
    }

    private val periods = object : PeriodNavigator {
        override suspend fun prepareCurrent() = error("a debt row sets no limit by hand")

        override suspend fun previousPeriodId(fromId: String): String? = null

        override suspend fun nextPeriodId(fromId: String): String? = null
    }

    private fun setup(): ChatSetup {
        val executor = ActionExecutor(
            SetActionCatalog(setOf(CreateCategoryAction(RoomCategoryRepository(db, clock, ids)))),
            PolicyEngine { GateDecision.Allowed },
        ) { _, _, _ -> error("a confirmed row never goes back to review") }
        return ChatSetup(executor, periods, CategoryMaker(executor, icons), clock)
    }

    private val validator get() = ProposalValidator(RoomReviewFacts(db), { _, _, _ -> false }, clock)

    private suspend fun save(row: Proposal.CreateCategory): PennyResult<Unit> {
        val checked = validator.validate(listOf(row)).single()
        assertTrue(checked.isComplete, "the reviewed row is ready: $checked")
        return setup().save(listOf(checked)) { id -> ActionContext(Channel.CHAT, locked = false, confirmedBy = Confirmation.Proposal(id)) }
    }

    @Test fun savingTheReviewedEmiMakesTheCategoryItsDebtDetailAndTheDerivedLimit() = runUnit {
        val row = Proposal.CreateCategory(
            "row-1",
            "Bike loan",
            income = false,
            bucket = Bucket.DEBT,
            debt = DebtDraft(DebtType.EMI, amount = "4200", emisLeft = "14", dueDay = "5"),
        )
        assertIs<PennyResult.Ok<Unit>>(save(row))

        val category = assertNotNull(db.categoryDao().allLive().firstOrNull { it.name == "Bike loan" })
        assertEquals("DEBT", category.defaultBucket)
        assertEquals(1, category.flexibility, "debt has no flexibility")
        val store = RoomDebtStore(db, clock, DebtLimitSync(db, clock, ids))
        val detail = assertNotNull(store.find(category.id)).detail
        assertEquals(DebtType.EMI, detail.type)
        assertEquals(Money.rupees(4_200), detail.emiAmount)
        assertEquals(5, detail.dueDay)
        assertEquals(YearMonth.of(2026, 8).plusMonths(13), detail.lastDueMonth, "14 EMIs left counted from August 2026, this month first")
        val period = db.budgetPeriodDao().covering("2026-08-11")!!.id
        assertEquals(Money.rupees(4_200).minor, db.budgetLimitDao().find(period, category.id)!!.limitMinor, "Aug 5 is in this period")
    }

    @Test fun savingAReviewedBorrowedDebtKeepsTheCounterpartyAndTheDueDate() = runUnit {
        val row = Proposal.CreateCategory(
            "row-1",
            "Asha",
            income = false,
            bucket = Bucket.DEBT,
            debt = DebtDraft(DebtType.BORROWED, amount = "20000", counterparty = "Asha", dueOn = java.time.LocalDate.parse("2026-08-20")),
        )
        assertIs<PennyResult.Ok<Unit>>(save(row))
        val category = db.categoryDao().allLive().first { it.name == "Asha" }
        val detail = assertNotNull(RoomDebtStore(db, clock, DebtLimitSync(db, clock, ids)).find(category.id)).detail
        assertEquals(Triple(DebtType.BORROWED, Money.rupees(20_000), "Asha"), Triple(detail.type, detail.totalOwed, detail.counterparty))
        val period = db.budgetPeriodDao().covering("2026-08-11")!!.id
        assertEquals(Money.rupees(20_000).minor, db.budgetLimitDao().find(period, category.id)!!.limitMinor, "owed money is due in this period")
    }
}
