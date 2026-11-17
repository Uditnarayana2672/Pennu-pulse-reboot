package app.pennypulse.feature.categories

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.core.ui.preview.DevIcons
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class CategoriesScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun shoot(name: String, state: CategoriesUiState) {
        rule.setContent { PhoneFrame { CategoriesContent(state, CategoriesActions()) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val list = CategoriesUiState(items = DevData.expenseCategories, loaded = true, iconChoices = DevIcons.choices)
    private val food get() = DevData.expenseCategories.first { it.category.templateKey == "food" }.category

    private fun editForm(c: app.pennypulse.domain.model.Category = food) = CategoryForm(
        id = c.id,
        kind = c.kind,
        name = c.name,
        icon = c.icon,
        bucket = c.bucket ?: Bucket.NEEDS,
        pinned = c.pinned,
        originalBucket = c.bucket,
        system = c.system,
    )

    @Test fun categoriesExpense() = shoot("categories", list)

    @Test fun categoriesIncome() = shoot("categories-income", list.copy(kind = CategoryKind.INCOME, items = DevData.incomeCategories))

    @Test fun categoriesEmptyOfActive() = shoot(
        "categories-empty",
        list.copy(
            items = DevData.expenseCategories.map {
                it.copy(category = it.category.copy(archived = true, pinned = false))
            },
        ),
    )

    @Test fun sheetEdit() = shoot("sheet-category", list.copy(form = editForm()))

    /** "Delete this category?" over the edit dialog (Udit, 17 Nov 2026), the same card as the Records delete question. */
    @Test fun sheetDeleteConfirm() = shoot("sheet-category-delete", list.copy(form = editForm().copy(confirmDelete = true)))

    @Test fun sheetNew() = shoot("sheet-category-new", list.copy(form = CategoryForm(id = null, kind = CategoryKind.EXPENSE)))

    @Test fun sheetApplyPast() = shoot("sheet-category-apply-past", list.copy(form = editForm().copy(bucket = Bucket.NEEDS)))

    @Test fun sheetHardDuplicate() = shoot(
        "sheet-category-duplicate",
        list.copy(
            form = CategoryForm(
                id = null,
                kind = CategoryKind.EXPENSE,
                name = "food",
                error = FormError(
                    "DUPLICATE_CATEGORY_NAME",
                    "A expense category called “food” already exists. This one cannot be overridden.",
                    soft = false,
                ),
            ),
        ),
    )

    @Test fun sheetNearDuplicate() = shoot(
        "sheet-category-near",
        list.copy(
            form = CategoryForm(
                id = null,
                kind = CategoryKind.EXPENSE,
                name = "Grocery",
                error = FormError(
                    "NEAR_DUPLICATE_CATEGORY",
                    "Very close to “Groceries”. Merging into it usually beats a second category.",
                    soft = true,
                ),
            ),
        ),
    )

    @Test fun sheetNotEmptyOnDelete() = shoot(
        "sheet-category-not-empty",
        list.copy(
            form = editForm().copy(
                error = FormError(
                    "CATEGORY_NOT_EMPTY",
                    "12 transactions still use this category. Archive or merge it instead.",
                    soft = false,
                ),
            ),
        ),
    )

    @Test fun sheetMerge() = shoot(
        "sheet-merge",
        list.copy(
            form = editForm(),
            merge = MergeForm(food, 12, DevData.expenseCategories.map { it.category }.filter { it.id != food.id }),
        ),
    )

    @Test fun sheetMergeWithTargetChosen() = shoot(
        "sheet-merge-chosen",
        list.copy(
            form = editForm(),
            merge = MergeForm(
                food,
                12,
                DevData.expenseCategories.map {
                    it.category
                }.filter { it.id != food.id },
                targetId = "c-groceries",
            ),
        ),
    )

    @Test fun categoriesDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("categories-daylight", list) }

    @Test fun categoriesParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("categories-parchment", list) }

    @Test fun categoriesRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("categories-royal", list) }

    @Test fun categoriesLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("categories-lilac", list) }
}
