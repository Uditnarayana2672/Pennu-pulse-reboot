package app.pennypulse.domain.category

import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryWithStats

/** S-CA-2: pinned first, then active before archived, then `sort_order`; ties by name so the order is stable. */
object CategoryOrdering {
    val list: Comparator<Category> =
        compareByDescending<Category> { it.pinned }
            .thenBy { it.archived }
            .thenBy { it.sortOrder ?: Int.MAX_VALUE }
            .thenBy { NameNormalizer.normalize(it.name) }

    fun sorted(items: List<CategoryWithStats>): List<CategoryWithStats> = items.sortedWith { a, b -> list.compare(a.category, b.category) }

    /** S-CA-1: "12 active · 0 archived". */
    fun counts(items: List<CategoryWithStats>): Pair<Int, Int> =
        items.count { !it.category.archived } to items.count { it.category.archived }

    /** S-CA-13: the entry grid and pickers hold only active categories; an empty kind shows "Add a category". */
    fun isEmptyOfActive(items: List<CategoryWithStats>) = items.none { !it.category.archived }
}
