package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SetupKind
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.review.Proposal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** P13 part G, AI-U06: "add Gym and Pet care, food 8000, travel 3000, rest same as last month" becomes form rows in an order that gives the right result. */
class SetupRoutingTest {
    private var n = 0
    private val router = Router { "row-${n++}" }

    private fun input(text: String): PreparedInput =
        Preparer.prepare(
            PrepareRequest(
                text = text,
                language = Language.EN,
                today = LocalDate.parse("2026-11-22"),
                categories = listOf(CategoryOption("c-food", "Food", income = false), CategoryOption("c-travel", "Travel", income = false)),
            ),
        )

    private fun route(input: PreparedInput, vararg parts: Segment): List<Task> = router.route(
        Checked(Understanding(parts.toList(), "fake"), emptyList(), 0),
        input,
    )

    private fun setup(input: PreparedInput, from: String, to: String, fields: SegmentFields.Setup) = Segment(input.at(from)..input.at(to), Intent.SETUP, fields)

    @Test fun categoriesComeFirstThenTheCopyThenTheLimitsWhateverOrderTheyWereSaid() {
        val i = input("add Gym and Pet care, food 8000, travel 3000, rest same as last month")
        val tasks = route(
            i,
            setup(i, "Gym", "Gym", SegmentFields.Setup(SetupKind.CREATE_CATEGORY, nameWords = i.at("Gym")..i.at("Gym"))),
            setup(i, "Pet", "care", SegmentFields.Setup(SetupKind.CREATE_CATEGORY, nameWords = i.at("Pet")..i.at("care"))),
            setup(i, "food", "8000", SegmentFields.Setup(SetupKind.SET_LIMIT, categoryId = "c-food", amountId = i.amountAt("8000"))),
            setup(i, "travel", "3000", SegmentFields.Setup(SetupKind.SET_LIMIT, categoryId = "c-travel", amountId = i.amountAt("3000"))),
            setup(i, "rest", "month", SegmentFields.Setup(SetupKind.COPY_LAST_MONTH)),
        )
        val rows = assertIs<Task.Setup>(tasks.single()).rows
        assertEquals(
            listOf("CreateCategory:Gym", "CreateCategory:Pet care", "CopyBudgets", "SetLimit:c-food:800000", "SetLimit:c-travel:300000"),
            rows.map {
                when (it) {
                    is Proposal.CreateCategory -> "CreateCategory:${it.name}"
                    is Proposal.CopyBudgets -> "CopyBudgets"
                    is Proposal.SetLimit -> "SetLimit:${it.categoryId}:${it.amount?.minor}"
                    else -> error("unexpected $it")
                }
            },
            "the copy precedes the limits, so a limit the person named overrides the copied one",
        )
        assertEquals(rows.size, rows.map { it.id }.toSet().size, "every row has its own id")
    }

    @Test fun aLimitForACategoryThatDoesNotExistYetNamesItAndAnAmountNeverSaidStaysEmpty() {
        val i = input("pet care 2000 and gym limit")
        val tasks = route(
            i,
            setup(i, "pet", "2000", SegmentFields.Setup(SetupKind.SET_LIMIT, nameWords = i.at("pet")..i.at("care"), amountId = i.amountAt("2000"))),
            setup(i, "gym", "limit", SegmentFields.Setup(SetupKind.SET_LIMIT, nameWords = i.at("gym")..i.at("gym"))),
        )
        val (pet, gym) = assertIs<Task.Setup>(tasks.single()).rows.map { it as Proposal.SetLimit }
        assertEquals("Pet care", pet.newCategoryName)
        assertEquals(Money(200_000), pet.amount)
        assertEquals(null, gym.amount, "the amount is never invented: the form asks for it")
        assertTrue(!gym.isComplete)
    }

    @Test fun twoCopiesAreOneAndAPartWithNeitherNameNorCategoryIsDropped() {
        val i = input("same as last month and same again and a limit")
        val tasks = route(
            i,
            setup(i, "same", "month", SegmentFields.Setup(SetupKind.COPY_LAST_MONTH)),
            setup(i, "again", "again", SegmentFields.Setup(SetupKind.COPY_LAST_MONTH)),
            setup(i, "limit", "limit", SegmentFields.Setup(SetupKind.SET_LIMIT)),
        )
        assertEquals(1, assertIs<Task.Setup>(tasks.single()).rows.size)
    }

    @Test fun anAccountIsMadeWithItsOpeningBalanceAndATypeTheAppOffers() {
        val i = input("add SBI savings account with 50000")
        val a = assertIs<Task.Setup>(
            route(
                i,
                setup(
                    i,
                    "SBI",
                    "50000",
                    SegmentFields.Setup(SetupKind.CREATE_ACCOUNT, nameWords = i.at("SBI")..i.at("SBI"), amountId = i.amountAt("50000"), accountType = "crypto"),
                ),
            ).single(),
        ).rows.single() as Proposal.CreateAccount
        assertEquals(Triple("SBI", "bank", Money(5_000_000)), Triple(a.name, a.type, a.opening), "an unknown type falls back to bank")
    }

    @Test fun theIncomeSplitIsNotARowAndStaysForTheRunner() {
        val i = input("set my income split")
        val tasks = route(i, setup(i, "set", "split", SegmentFields.Setup(SetupKind.SET_INCOME_SPLIT)))
        assertIs<Task.Later>(tasks.single())
    }
}
