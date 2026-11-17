package app.pennypulse.feature.budget

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.domain.budget.BudgetProblem
import app.pennypulse.domain.budget.CLOSED_PERIOD
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.result.PennyError
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class BudgetUiTest {
    @get:Rule val rule = createComposeRule()

    @Test fun headerShowsTheSeedFiguresAndTheCarryNote() {
        rule.setContent { PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board()), BudgetActions()) } }
        rule.onNodeWithText("₹26,250").assertExists()
        rule.onNodeWithText("₹21,000").assertExists()
        rule.onNodeWithText("₹5,250").assertExists()
        rule.onNodeWithText("₹17,823 spent of ₹21,000 · pace 45.2%").assertExists()
        rule.onNodeWithText("Carried from last period").assertExists()
        rule.onNodeWithText("28 Jul – 27 Aug").assertExists()
    }

    @Test fun aFirstPeriodSaysNothingWasCarriedIn() {
        rule.setContent { PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board(carried = false)), BudgetActions()) } }
        rule.onNodeWithText("First period · nothing carried in").assertExists()
    }

    @Test fun overAllocationIsLabelledAndNeverShownAsANegativeNumber() {
        rule.setContent {
            PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board(income = 1_500_000L)), BudgetActions()) }
        }
        rule.onNodeWithText("OVER-ALLOCATED").assertExists()
        rule.onNodeWithText("₹6,000").assertExists() // |15,000 - 21,000|
    }

    @Test fun rowsShowStatusTheOverageInRupeesAndSortCommittedFirst() {
        rule.setContent { PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board()), BudgetActions()) } }
        rule.onNodeWithText("BREACHED").assertExists()
        rule.onNodeWithText("₹333 over").assertExists()
        rule.onNodeWithText("NEEDS · COMMITTED").assertExists()
    }

    @Test fun tappingARowOpensItsLimit() {
        var opened: String? = null
        val board = BudgetFixtures.board()
        rule.setContent { PhoneFrame { BudgetContent(BudgetUiState(board = board), BudgetActions(onOpenLimit = { opened = it })) } }
        rule.onNodeWithText("Food").performScrollTo().performClick()
        assertEquals(board.model.rows.first { it.limit.name == "Food" }.limit.categoryId, opened)
    }

    @Test fun aClosedPeriodIsReadOnly() {
        var opened = false
        var income = false
        rule.setContent {
            PhoneFrame {
                BudgetContent(
                    BudgetUiState(board = BudgetFixtures.board(closed = true)),
                    BudgetActions(onOpenLimit = { opened = true }, onOpenIncome = {
                        income =
                            true
                    }),
                )
            }
        }
        rule.onNodeWithText("This period has closed. Its figures are read-only.").assertExists()
        rule.onNodeWithText("Food").performScrollTo().performClick()
        rule.onNodeWithText("₹26,250").performClick()
        assertTrue(!opened && !income)
        rule.onAllNodesWithText("Edit").assertCountEquals(0)
    }

    @Test fun nextIsDisabledOnThePeriodBeyondTheCurrentOne() {
        rule.setContent { PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board(closed = true).copy(hasNext = false)), BudgetActions()) } }
        rule.onNodeWithContentDescription("Next period").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Previous period").assertIsEnabled()
    }

    @Test fun theBudgetPageOffersNewCategoryAndEmptyStateGuidance() {
        var added = false
        rule.setContent {
            PhoneFrame {
                BudgetContent(BudgetUiState(board = BudgetFixtures.board(withLimits = false, carried = false)), BudgetActions(onNewCategory = { added = true }))
            }
        }
        rule.onNodeWithText("No limits yet. Set one on any category below.").assertExists()
        rule.onAllNodesWithText("Set budget from last month").assertCountEquals(0) // nothing to copy here
        rule.onAllNodesWithText("Nothing spent, no limit").assertCountEquals(9)
        rule.onNodeWithText("₹2,530 spent with no limit").assertExists()
        rule.onNodeWithText("New category").performScrollTo().performClick()
        assertTrue(added)
    }

    @Test fun limitSheetShowsFlexNotesAndRemoveOnlyWhenALimitExists() {
        rule.setContent {
            PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board(), limit = BudgetFixtures.limitForm(flexibility = 1)), BudgetActions()) }
        }
        rule.onNodeWithText("Committed — excluded from safe-to-spend").assertExists()
        rule.onNodeWithContentDescription("Remove limit").assertExists()
        rule.onNodeWithText("WANTS bucket · 28 Jul – 27 Aug").assertExists()
    }

    @Test fun flexibilityNotesSayHardOrEasyToCutBack() {
        rule.setContent {
            PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board(), limit = BudgetFixtures.limitForm(flexibility = 4)), BudgetActions()) }
        }
        rule.onNodeWithText("Counts as day-to-day money · easy to cut back").assertExists()
    }

    /** P7 §0.4.4: an empty or zero limit is refused with its own line. */
    @Test fun aZeroLimitSaysEnterALimitAboveZero() {
        rule.setContent {
            PhoneFrame {
                BudgetContent(
                    BudgetUiState(board = BudgetFixtures.board(), limit = BudgetFixtures.limitForm().copy(amount = "0", error = true)),
                    BudgetActions(),
                )
            }
        }
        rule.onNodeWithText("Enter a limit above ₹0").assertExists()
    }

    /** P7 §0.5.1/2: an upcoming period with nothing in it explains itself and offers the copy and a new category. */
    @Test fun anUpcomingEmptyPeriodOffersTheCopyAndANewCategory() {
        var copied = 0
        var added = 0
        val board = BudgetFixtures.board(withLimits = false, carried = false).copy(isUpcoming = true, canCopyPrevious = true)
        rule.setContent {
            PhoneFrame { BudgetContent(BudgetUiState(board = board), BudgetActions(onCopyPrevious = { copied++ }, onNewCategory = { added++ })) }
        }
        rule.onNodeWithText("An upcoming period. Limits you set here start when it begins.").assertExists()
        rule.onNodeWithText("No limits yet. Set one on any category below, or copy last month’s budget.").assertExists()
        rule.onNodeWithText("Set budget from last month").performScrollTo().performClick()
        rule.onNodeWithText("New category").performScrollTo().performClick()
        assertEquals(listOf(1, 1), listOf(copied, added))
    }

    @Test fun copiedLimitsSayCopiedFromLastMonth() {
        rule.setContent { PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board().copy(copiedFromPrevious = true)), BudgetActions()) } }
        rule.onNodeWithText("Copied from last month").assertExists()
    }

    /** P7 §0.5.3: "Set limit" on a not-budgeted row is a real button. */
    @Test fun theSetLimitPillOpensTheLimitDialog() {
        var opened: String? = null
        rule.setContent {
            PhoneFrame {
                BudgetContent(
                    BudgetUiState(board = BudgetFixtures.board(withLimits = false, carried = false)),
                    BudgetActions(onOpenLimit = {
                        opened =
                            it
                    }),
                )
            }
        }
        rule.onAllNodesWithText("Set limit")[0].performScrollTo().performClick()
        assertNotNull(opened)
    }

    @Test fun aNewLimitHasNoRemoveButton() {
        rule.setContent {
            PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board(), limit = BudgetFixtures.limitForm(exists = false)), BudgetActions()) }
        }
        rule.onAllNodesWithText("Save limit").assertCountEquals(1)
        rule.onAllNodes(hasContentDescription("Remove limit")).assertCountEquals(0)
    }

    @Test fun incomeSheetBlocksSaveUntilTheFourTotalOneHundred() {
        rule.setContent {
            PhoneFrame {
                BudgetContent(BudgetUiState(board = BudgetFixtures.board(), income = IncomeForm("26250", BucketPercentages(50, 30, 15, 0))), BudgetActions())
            }
        }
        rule.onNodeWithText("BUCKET_PERCENTAGES_INVALID — the four must total exactly 100.").assertExists()
        rule.onNodeWithText("95% of income allocated across buckets").assertExists()
        rule.onNodeWithText("Save budget").assertIsNotEnabled()
    }

    @Test fun incomeSheetStepsAFiveEachTap() {
        val bumps = mutableListOf<Pair<Bucket, Int>>()
        rule.setContent {
            PhoneFrame {
                BudgetContent(
                    BudgetUiState(board = BudgetFixtures.board(), income = IncomeForm("26250", BucketPercentages(50, 30, 20, 0))),
                    BudgetActions(onBump = { b, n -> bumps += b to n }),
                )
            }
        }
        rule.onNodeWithContentDescription("Increase WANTS").performClick()
        rule.onNodeWithContentDescription("Decrease NEEDS").performClick()
        assertEquals(listOf(Bucket.WANTS to 1, Bucket.NEEDS to -1), bumps)
        rule.onNodeWithText("Save budget").assertIsEnabled()
    }

    @Test fun bucketsExpandToTargetsAllocationsAndNotes() {
        rule.setContent { PhoneFrame { BudgetContent(BudgetUiState(board = BudgetFixtures.board()), BudgetActions()) } }
        rule.onNodeWithText("50 · 30 · 20 · 0").assertExists()
        rule.onNodeWithText("Buckets").performClick()
        rule.onNodeWithText("Nothing allocated yet").assertExists() // FUTURE has a target and no limits
    }

    /** S1-C1: a refused write says exactly what the page said before the writes moved behind actions. */
    @Test fun aRefusedWriteShowsTodaysWords() {
        val res = ApplicationProvider.getApplicationContext<Context>()
        fun detail(error: PennyError) = failureDetail(error, res::getString)
        fun problem(p: BudgetProblem) = detail(PennyError.Validation(mapOf(BudgetProblem.FIELD to p.key)))
        assertNull(detail(PennyError.Conflict(CLOSED_PERIOD)))
        assertEquals("INCOME_CATEGORY_NOT_BUDGETABLE", detail(PennyError.Conflict("INCOME_CATEGORY_NOT_BUDGETABLE")))
        assertEquals("This period already has limits", problem(BudgetProblem.ALREADY_HAS_LIMITS))
        assertEquals("Enter a limit between ₹0 and ₹99,99,99,999", problem(BudgetProblem.LIMIT_RANGE))
        assertEquals(BudgetProblem.entries.size, BudgetProblem.entries.map(::problem).toSet().size, "every problem has its own words")
        assertNull(detail(PennyError.Unexpected("SQLiteException")))
    }
}
