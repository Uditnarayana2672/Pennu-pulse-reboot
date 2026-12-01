package app.pennypulse.domain.category

import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.CategoryKind
import java.text.Normalizer

/** The single normalisation used for `name_normalized` on categories and accounts (C-16, S-AC-10). */
object NameNormalizer {
    private val whitespace = Regex("\\s+")

    fun normalize(name: String): String =
        Normalizer
            .normalize(name, Normalizer.Form.NFKC)
            .trim()
            .lowercase()
            .replace(whitespace, " ")
}

enum class CategoryErrorCode {
    VALIDATION_ERROR,
    DUPLICATE_CATEGORY_NAME,
    PIN_LIMIT_REACHED,
    CATEGORY_NOT_EMPTY,
    SYSTEM_CATEGORY,
    EXCLUDED_WITH_LIVE_LIMIT,

    /** P18: the Debt details are missing or wrong. The message names the fields. */
    DEBT_DETAILS_INVALID,

    /** P18, DT-C9: a category leaving Debt needs a flexibility chosen. */
    FLEXIBILITY_REQUIRED,

    /** P18: a category with a Debt schedule is archived, never merged: its schedule and limits would have nowhere to go. */
    DEBT_CANNOT_MERGE,
}

enum class CategoryWarningCode { NEAR_DUPLICATE_CATEGORY, ARCHIVED_NAME_COLLISION }

sealed interface CategoryValidation {
    data object Ok : CategoryValidation

    data class Warning(val code: CategoryWarningCode, val otherName: String) : CategoryValidation

    data class Error(val code: CategoryErrorCode, val message: String) : CategoryValidation
}

/** The parts of an existing category the validators need. */
data class CategoryPeer(val id: String, val name: String, val kind: CategoryKind, val archived: Boolean, val pinned: Boolean)

data class CategoryDraft(val id: String?, val name: String, val kind: CategoryKind, val pinned: Boolean)

object CategoryValidator {
    const val MAX_PINNED_PER_KIND = 4

    /**
     * S-CA-6 / S-CA-7. [forceNearDuplicate] is the user's "Add anyway" after a soft warning.
     * Order matters: required name, exact duplicate (hard), near duplicate (soft), pin limit.
     */
    fun validate(
        draft: CategoryDraft,
        peers: List<CategoryPeer>,
        forceNearDuplicate: Boolean = false,
    ): CategoryValidation {
        val normalized = NameNormalizer.normalize(draft.name)
        if (normalized.isEmpty()) {
            return CategoryValidation.Error(CategoryErrorCode.VALIDATION_ERROR, "A name is required.")
        }
        val sameKind = peers.filter { it.kind == draft.kind && it.id != draft.id }
        val active = sameKind.filter { !it.archived }
        active.firstOrNull { NameNormalizer.normalize(it.name) == normalized }?.let {
            return CategoryValidation.Error(
                CategoryErrorCode.DUPLICATE_CATEGORY_NAME,
                "A ${draft.kind.name.lowercase()} category called “${draft.name.trim()}” already exists. This one cannot be overridden.",
            )
        }
        val near = active.firstOrNull { isNearDuplicate(NameNormalizer.normalize(it.name), normalized) }
        if (near != null && !forceNearDuplicate) {
            return CategoryValidation.Warning(CategoryWarningCode.NEAR_DUPLICATE_CATEGORY, near.name)
        }
        if (draft.pinned && peers.count { it.kind == draft.kind && it.pinned && it.id != draft.id } >= MAX_PINNED_PER_KIND) {
            return CategoryValidation.Error(
                CategoryErrorCode.PIN_LIMIT_REACHED,
                "Four pinned categories per kind is the limit. Unpin one first.",
            )
        }
        // C-17: allowed (the unique index excludes archived rows) but warn, restoring it would collide.
        sameKind.firstOrNull { it.archived && NameNormalizer.normalize(it.name) == normalized }?.let {
            return CategoryValidation.Warning(CategoryWarningCode.ARCHIVED_NAME_COLLISION, it.name)
        }
        return CategoryValidation.Ok
    }

    /** Substring either way, or the same first 4 characters when the new name is longer than 3. */
    fun isNearDuplicate(
        existing: String,
        candidate: String,
    ): Boolean =
        existing.contains(candidate) ||
            candidate.contains(existing) ||
            (candidate.length > 3 && existing.take(4) == candidate.take(4))

    /** S-CA-10 / ADR-03: hard delete only when nothing references the category in any period. */
    fun canHardDelete(
        transactionCount: Int,
        limitCount: Int,
        isSystem: Boolean,
    ): CategoryValidation =
        when {
            isSystem -> CategoryValidation.Error(CategoryErrorCode.SYSTEM_CATEGORY, "System categories can never be deleted.")
            transactionCount > 0 ->
                CategoryValidation.Error(
                    CategoryErrorCode.CATEGORY_NOT_EMPTY,
                    "$transactionCount transactions still use this category. Archive or merge it instead.",
                )
            limitCount > 0 ->
                CategoryValidation.Error(
                    CategoryErrorCode.CATEGORY_NOT_EMPTY,
                    "$limitCount limits still reference this category. Remove them or archive it instead.",
                )
            else -> CategoryValidation.Ok
        }

    /** C-22: a bucket change to EXCLUDED is blocked while a live limit exists. */
    fun validateBucketChange(
        newBucket: Bucket,
        hasLiveLimit: Boolean,
    ): CategoryValidation =
        if (newBucket == Bucket.EXCLUDED && hasLiveLimit) {
            CategoryValidation.Error(CategoryErrorCode.EXCLUDED_WITH_LIVE_LIMIT, "Remove this category's limits before excluding it.")
        } else {
            CategoryValidation.Ok
        }
}

enum class LimitErrorCode { INCOME_CATEGORY_NOT_BUDGETABLE, EXCLUDED_CATEGORY_NOT_BUDGETABLE }

/** S-BU-13 / A5: the cross-table rule the deployed trigger enforced; here, plus a DAO-level test. */
object BudgetLimitValidator {
    fun validate(
        kind: CategoryKind,
        bucket: Bucket?,
    ): LimitErrorCode? =
        when {
            kind == CategoryKind.INCOME -> LimitErrorCode.INCOME_CATEGORY_NOT_BUDGETABLE
            bucket == Bucket.EXCLUDED -> LimitErrorCode.EXCLUDED_CATEGORY_NOT_BUDGETABLE
            else -> null
        }
}
