package app.pennypulse.core.actions.categories

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.ActionSpec
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.OutputField
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.repo.CategoryEdit
import app.pennypulse.domain.repo.CategoryOutcome
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.CategoryWriter
import app.pennypulse.domain.repo.MergeOutcome
import app.pennypulse.domain.repo.NewCategory
import app.pennypulse.domain.result.PennyResult
import kotlinx.coroutines.flow.first

/*
 * Category actions (LLD 04 §5, P8 part E). The repository already answers with rich outcomes (saved, a soft warning to confirm,
 * or rejected with a code), so a refusal is an Ok outcome the screen shows exactly as before, not a PennyError.
 */

private fun spec(
    name: ActionName,
    kind: ActionKind = ActionKind.WRITE,
    outputFields: List<OutputField> = listOf(OutputField("outcome", Sensitivity.PUBLIC)),
) = ActionSpec(name, kind, FeatureKey.SCREENS_ALL, lockSafe = false, outputFields = outputFields)

/** Input for `create_category`. [confirmWarning] is the user's "Add anyway" after a near-duplicate warning. */
data class CreateCategoryInput(val new: NewCategory, val confirmWarning: Boolean = false)

/** Input for `rename_category`: the whole edit dialog (name, icon, bucket, pin, apply to past). */
data class UpdateCategoryInput(val id: String, val edit: CategoryEdit, val confirmWarning: Boolean = false)

/** Input for `merge_categories`: everything in [sourceId] moves to [targetId]. */
data class MergeCategoriesInput(val sourceId: String, val targetId: String)

class CreateCategoryAction(private val writer: CategoryWriter) : Action<CreateCategoryInput, CategoryOutcome> {
    override val spec = spec(NAME)

    override suspend fun run(
        input: CreateCategoryInput,
        ctx: ActionContext,
    ): PennyResult<CategoryOutcome> = PennyResult.Ok(writer.create(input.new, input.confirmWarning))

    companion object {
        val NAME = ActionName("create_category")
    }
}

/** `rename_category` (LLD 04's name for the category update): the edit dialog's save. */
class RenameCategoryAction(private val writer: CategoryWriter) : Action<UpdateCategoryInput, CategoryOutcome> {
    override val spec = spec(NAME)

    override suspend fun run(
        input: UpdateCategoryInput,
        ctx: ActionContext,
    ): PennyResult<CategoryOutcome> = PennyResult.Ok(writer.update(input.id, input.edit, input.confirmWarning))

    companion object {
        val NAME = ActionName("rename_category")
    }
}

class ArchiveCategoryAction(private val writer: CategoryWriter) : Action<String, CategoryOutcome> {
    override val spec = spec(NAME)

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<CategoryOutcome> = PennyResult.Ok(writer.archive(input))

    companion object {
        val NAME = ActionName("archive_category")
    }
}

/** `restore_category` (approved in Phase 0). A restore can collide with a name created while it was archived (C-17). */
class RestoreCategoryAction(private val writer: CategoryWriter) : Action<String, CategoryOutcome> {
    override val spec = spec(NAME)

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<CategoryOutcome> = PennyResult.Ok(writer.restore(input))

    companion object {
        val NAME = ActionName("restore_category")
    }
}

/** `delete_category` (DESTRUCTIVE, approved in Phase 0): only a category nothing ever used can go (ADR-03). */
class DeleteCategoryAction(private val writer: CategoryWriter) : Action<String, CategoryOutcome> {
    override val spec = spec(NAME, kind = ActionKind.DESTRUCTIVE)

    override suspend fun run(
        input: String,
        ctx: ActionContext,
    ): PennyResult<CategoryOutcome> = PennyResult.Ok(writer.hardDelete(input))

    companion object {
        val NAME = ActionName("delete_category")
    }
}

/** `merge_categories` (DESTRUCTIVE): tombstone merge in one transaction (ADR-11, C-18, C-19). The merge sheet is the confirmation. */
class MergeCategoriesAction(private val writer: CategoryWriter) : Action<MergeCategoriesInput, MergeOutcome> {
    override val spec = spec(NAME, kind = ActionKind.DESTRUCTIVE)

    override suspend fun run(
        input: MergeCategoriesInput,
        ctx: ActionContext,
    ): PennyResult<MergeOutcome> = PennyResult.Ok(writer.merge(input.sourceId, input.targetId))

    companion object {
        val NAME = ActionName("merge_categories")
    }
}

/** `list_categories` (READ): names, kinds, buckets and usage, all PUBLIC. Input: the kind. */
class ListCategoriesAction(private val reader: CategoryReader) : Action<CategoryKind, List<CategoryWithStats>> {
    override val spec =
        spec(
            NAME,
            kind = ActionKind.READ,
            outputFields =
            listOf(
                OutputField("id", Sensitivity.PUBLIC),
                OutputField("name", Sensitivity.PUBLIC),
                OutputField("bucket", Sensitivity.PUBLIC),
                OutputField("archived", Sensitivity.PUBLIC),
                OutputField("usage", Sensitivity.PUBLIC),
            ),
        )

    override suspend fun run(
        input: CategoryKind,
        ctx: ActionContext,
    ): PennyResult<List<CategoryWithStats>> = PennyResult.Ok(reader.observe(input).first())

    companion object {
        val NAME = ActionName("list_categories")
    }
}
