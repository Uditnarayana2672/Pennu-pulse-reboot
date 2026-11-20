package app.pennypulse.core.actions.categories

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.Confirmation
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.domain.category.CategoryErrorCode
import app.pennypulse.domain.category.CategoryValidation
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryStats
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.CategoryWriter
import app.pennypulse.domain.repo.MergeOutcome
import app.pennypulse.domain.repo.MergeSummary
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class CategoryActionsTest {
    private val food = Category("food", "Food", null, "tabler:utensils", "#000000", CategoryKind.EXPENSE, Bucket.WANTS, 3, false, false, false)
    private val calls = mutableListOf<String>()
    private val rejected = CategoryOutcome.Rejected(CategoryValidation.Error(CategoryErrorCode.VALIDATION_ERROR, "in use"))
    private val categories =
        object : CategoryReader, CategoryWriter {
            override fun observe(kind: CategoryKind): Flow<List<CategoryWithStats>> = flowOf(listOf(CategoryWithStats(food, CategoryStats.NONE)))

            override suspend fun get(id: String): Category? = food

            override suspend fun transactionCount(id: String): Int = 0

            override suspend fun create(
                new: NewCategory,
                confirmWarning: Boolean,
            ): CategoryOutcome = saved("create ${new.name} $confirmWarning")

            override suspend fun update(
                id: String,
                edit: CategoryEdit,
                confirmWarning: Boolean,
            ): CategoryOutcome = saved("update $id ${edit.name}")

            override suspend fun archive(id: String): CategoryOutcome = saved("archive $id")

            override suspend fun restore(id: String): CategoryOutcome = saved("restore $id")

            override suspend fun merge(
                sourceId: String,
                targetId: String,
            ): MergeOutcome {
                calls += "merge $sourceId $targetId"
                return MergeOutcome.Merged(MergeSummary(4, 1, 0))
            }

            override suspend fun hardDelete(id: String): CategoryOutcome {
                calls += "delete $id"
                return rejected
            }

            private fun saved(call: String): CategoryOutcome {
                calls += call
                return CategoryOutcome.Saved(food)
            }
        }

    private val all =
        listOf(
            CreateCategoryAction(categories),
            RenameCategoryAction(categories),
            ArchiveCategoryAction(categories),
            RestoreCategoryAction(categories),
            DeleteCategoryAction(categories),
            MergeCategoriesAction(categories),
            ListCategoriesAction(categories),
        )
    private val executor = ActionExecutor(SetActionCatalog(all.toSet()), PolicyEngine { GateDecision.Allowed }, NoReviewSink)
    private val confirmed = ActionContext.MANUAL.copy(confirmedBy = Confirmation.Dialog)

    @Test fun specsMatchTheApprovedTable() {
        assertEquals(
            mapOf(
                "create_category" to ActionKind.WRITE,
                "rename_category" to ActionKind.WRITE,
                "archive_category" to ActionKind.WRITE,
                "restore_category" to ActionKind.WRITE,
                "delete_category" to ActionKind.DESTRUCTIVE,
                "merge_categories" to ActionKind.DESTRUCTIVE,
                "list_categories" to ActionKind.READ,
            ),
            all.associate { it.spec.name.value to it.spec.kind },
        )
        assertTrue(all.none { it.spec.lockSafe })
        assertTrue(all.flatMap { it.spec.outputFields }.all { it.sensitivity == Sensitivity.PUBLIC }, "category data is PUBLIC (LLD 04 §5)")
    }

    @Test fun writesPassTheRepositorysOutcomeThrough() =
        runTest {
            val new = NewCategory("Pets", "tabler:paw", CategoryKind.EXPENSE, Bucket.WANTS, null, false)
            val edit = CategoryEdit("Dining", "tabler:utensils", Bucket.WANTS, null, false)
            assertEquals(PennyResult.Ok(CategoryOutcome.Saved(food)), executor.run<CategoryOutcome>(CreateCategoryAction.NAME, CreateCategoryInput(new, true)))
            executor.run<CategoryOutcome>(RenameCategoryAction.NAME, UpdateCategoryInput("food", edit))
            executor.run<CategoryOutcome>(ArchiveCategoryAction.NAME, "food")
            executor.run<CategoryOutcome>(RestoreCategoryAction.NAME, "food")
            assertEquals(listOf("create Pets true", "update food Dining", "archive food", "restore food"), calls)
        }

    @Test fun aRefusalIsAnOkOutcomeTheScreenShowsAsBefore() =
        runTest {
            assertEquals(PennyResult.Ok(rejected), executor.run<CategoryOutcome>(DeleteCategoryAction.NAME, "food", confirmed))
        }

    @Test fun deleteAndMergeAskFirst() =
        runTest {
            assertIs<PennyError.NeedsConfirmation>((executor.run<CategoryOutcome>(DeleteCategoryAction.NAME, "food") as PennyResult.Err).error)
            assertIs<PennyError.NeedsConfirmation>(
                (executor.run<MergeOutcome>(MergeCategoriesAction.NAME, MergeCategoriesInput("food", "dining")) as PennyResult.Err).error,
            )
            assertTrue(calls.isEmpty())
            assertEquals(
                PennyResult.Ok(MergeOutcome.Merged(MergeSummary(4, 1, 0))),
                executor.run<MergeOutcome>(MergeCategoriesAction.NAME, MergeCategoriesInput("food", "dining"), confirmed),
            )
            assertEquals(listOf("merge food dining"), calls)
        }

    @Test fun listCategoriesReadsOneKind() =
        runTest {
            val list = (executor.run<List<CategoryWithStats>>(ListCategoriesAction.NAME, CategoryKind.EXPENSE) as PennyResult.Ok).value
            assertEquals(listOf("Food"), list.map { it.category.name })
        }
}
