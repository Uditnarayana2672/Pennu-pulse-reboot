package app.pennypulse.core.actions.review

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.categories.CreateCategoryInput
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult

/** Makes a category from a name the person typed, through `create_category`, with the icon that best fits the name. */
class CategoryMaker(private val executor: ActionExecutor, private val icons: IconCatalogRepository) {
    suspend fun make(
        name: String,
        mode: AddMode,
        ctx: ActionContext,
    ): PennyResult<String> {
        val kind = if (mode == AddMode.INCOME) CategoryKind.INCOME else CategoryKind.EXPENSE
        val icon = icons.search(name, kind).firstOrNull()?.token ?: DEFAULT_ICON
        val input = CreateCategoryInput(NewCategory(name, icon, kind, bucket = null, flexibility = null, pinned = false), confirmWarning = true)
        return when (val r = executor.execute(CreateCategoryAction.NAME, input, ctx)) {
            is PennyResult.Err -> r
            is PennyResult.Ok ->
                when (val outcome = r.value) {
                    is CategoryOutcome.Saved -> PennyResult.Ok(outcome.category.id)
                    else -> PennyResult.Err(PennyError.Validation(mapOf(ProposalService.FIELD to NEW_CATEGORY_REFUSED)))
                }
        }
    }

    companion object {
        const val NEW_CATEGORY_REFUSED = "review_new_category_refused"
        private const val DEFAULT_ICON = "tabler:dots"
    }
}
