package app.pennypulse.domain.repo

import app.pennypulse.domain.category.CategoryErrorCode
import app.pennypulse.domain.category.CategoryValidation
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.onboarding.DataCounts
import app.pennypulse.domain.onboarding.OnboardingPlan
import kotlinx.coroutines.flow.Flow

fun interface IdGenerator {
    fun newId(): String
}

/** One icon the picker can offer (S-CA-12): a row of icon_asset joined to its pack's renderer. */
data class IconChoice(val token: String, val packKey: String, val renderer: IconRenderer, val renderValue: String, val label: String)

enum class IconRenderer { GlyphFont, Unicode, ImageUrl }

interface IconCatalogRepository {
    /** Enabled assets of enabled packs the running build may use, filtered by [kind] (null = both) and a search [query]. */
    suspend fun search(query: String, kind: CategoryKind?): List<IconChoice>

    /** Every usable asset, for resolving `pack:name` tokens at render time. */
    suspend fun all(): List<IconChoice>
}

data class NewCategory(
    val name: String,
    val icon: String,
    val kind: CategoryKind,
    val bucket: Bucket?,
    val flexibility: Int?,
    val pinned: Boolean,
    /** P18: the schedule of a Debt category. Ignored for any other bucket; a Debt category without it shows "Add details". */
    val debt: DebtInput? = null,
)

data class CategoryEdit(
    val name: String,
    val icon: String,
    val bucket: Bucket?,
    val flexibility: Int?,
    val pinned: Boolean,
    /** Re-bucket past spend too. Off by default: rewriting history silently changes every month already seen (S-CA-5). */
    val applyBucketToPast: Boolean = false,
    /** P18: the schedule to save when the category is, or becomes, Debt. Required when a category becomes Debt (DT-C9). */
    val debt: DebtInput? = null,
)

sealed interface CategoryOutcome {
    data class Saved(val category: Category) : CategoryOutcome

    /** A soft warning; the caller may repeat the call with `confirmWarning = true` ("Add anyway"). */
    data class NeedsConfirmation(val warning: CategoryValidation.Warning) : CategoryOutcome

    data class Rejected(val error: CategoryValidation.Error) : CategoryOutcome
}

data class MergeSummary(val movedTransactions: Int, val summedLimits: Int, val movedLimits: Int)

sealed interface MergeOutcome {
    data class Merged(val summary: MergeSummary) : MergeOutcome

    data class Rejected(val code: CategoryErrorCode, val message: String) : MergeOutcome
}

/** What the category screens and pickers read (P8 part E: role-sized, S1-C3). */
interface CategoryReader {
    /** All categories of a kind (archived included), sorted for the list screen, with usage stats. */
    fun observe(kind: CategoryKind): Flow<List<CategoryWithStats>>

    suspend fun get(id: String): Category?

    suspend fun transactionCount(id: String): Int
}

/** Category writes. Called only by the category actions (P8 part E). */
interface CategoryWriter {
    suspend fun create(new: NewCategory, confirmWarning: Boolean = false): CategoryOutcome

    suspend fun update(id: String, edit: CategoryEdit, confirmWarning: Boolean = false): CategoryOutcome

    suspend fun archive(id: String): CategoryOutcome

    /** Restoring can collide with a name created while it was archived (C-17). */
    suspend fun restore(id: String): CategoryOutcome

    /** Tombstone merge in one transaction (ADR-11, C-18, C-19). */
    suspend fun merge(sourceId: String, targetId: String): MergeOutcome

    suspend fun hardDelete(id: String): CategoryOutcome
}

/** Both sides, as `RoomCategoryRepository` implements them. */
interface CategoryRepository :
    CategoryReader,
    CategoryWriter

interface OnboardingRepository {
    suspend fun templates(): List<CategoryTemplate>

    suspend fun counts(): DataCounts

    suspend fun profileExists(): Boolean

    /** Writes profile, categories, first period and limits in ONE transaction (S-ON-5). Returns the first category's id. */
    suspend fun create(plan: OnboardingPlan)

    /** Used by the replay guard's "Delete all data" offer (S-ON-9). The explicit exception to soft delete (S-G-10). */
    suspend fun deleteAllData()
}

interface AppLockRepository {
    val settings: Flow<AppLockSettings>

    suspend fun current(): AppLockSettings

    /** Stores only the PBKDF2 hash. Enabling replaces any previous PIN and clears the attempt counter. */
    suspend fun enable(pin: String)

    suspend fun disable()

    /** True and resets the counter when [pin] is right; false records a failure and may start a lockout. */
    suspend fun verify(pin: String): Boolean

    suspend fun setBiometric(enabled: Boolean)

    suspend fun setDelay(delay: AutoLockDelay)

    suspend fun setHideInRecents(hide: Boolean)
}
