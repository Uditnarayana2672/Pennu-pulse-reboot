package app.pennypulse.domain.model

import app.pennypulse.domain.money.Money
import java.time.LocalDate

data class Category(
    val id: String,
    val name: String,
    val shortLabel: String?,
    /** `pack:name` token, resolved through icon_asset; unknown tokens fall back to `tabler:dots`. */
    val icon: String,
    val colour: String,
    val kind: CategoryKind,
    val bucket: Bucket?,
    val flexibility: Int?,
    val pinned: Boolean,
    val archived: Boolean,
    val system: Boolean,
    val templateKey: String? = null,
    val mergedIntoCategoryId: String? = null,
    val sortOrder: Int? = null,
) {
    /** Four-or-so word label used on entry-grid tiles. */
    val label: String get() = shortLabel ?: name
}

/** `n txns · ₹total · last 10 Aug`, or "Never used" (S-CA-3). */
data class CategoryStats(val txnCount: Int, val total: Money, val lastDate: LocalDate?) {
    companion object {
        val NONE = CategoryStats(0, Money.ZERO, null)
    }
}

data class CategoryWithStats(val category: Category, val stats: CategoryStats)

/** A row of the deployed `category_template` table. */
data class CategoryTemplate(
    val key: String,
    val kind: CategoryKind,
    val name: String,
    val shortLabel: String,
    val icon: String,
    val colour: String,
    val bucket: Bucket?,
    val flexibility: Int?,
    val suggestedSharePct: Int?,
    val sortOrder: Int,
    val isStarter: Boolean,
) {
    /** `other`, `other_income` and the `unaccounted_*` pair are system categories (S-CA-10). */
    val isSystem: Boolean get() = key in SYSTEM_KEYS

    /** Created silently, never offered as a choice. */
    val isHidden: Boolean get() = key.startsWith("unaccounted_")

    /** Named by the user at onboarding: saved with no template_key. */
    val isCustom: Boolean get() = key.startsWith(CUSTOM_PREFIX)

    companion object {
        val SYSTEM_KEYS = setOf("other", "other_income", "unaccounted_out", "unaccounted_in")

        /** Pinned at onboarding, as in the comp: Food and Groceries (expense), Salary (income). */
        val PINNED_KEYS = setOf("food", "groceries", "salary")

        const val CUSTOM_PREFIX = "custom:"
        const val CUSTOM_ICON = "tabler:dots"
        const val CUSTOM_COLOUR = "#889096"
        const val CUSTOM_FLEXIBILITY = 3
    }
}
