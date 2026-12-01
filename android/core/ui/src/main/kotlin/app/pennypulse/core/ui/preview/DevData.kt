package app.pennypulse.core.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.pennypulse.core.ui.components.ProvideIcons
import app.pennypulse.core.ui.theme.PennyTheme
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryStats
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.model.CategoryWithStats
import app.pennypulse.domain.money.Money
import java.time.LocalDate

/**
 * Seed-scenario data for previews and screenshot tests ONLY (the comp's categories and the deployed templates).
 * Production code reads these from the database.
 */
object DevData {
    private fun tpl(key: String, name: String, label: String, icon: String, b: Bucket, flex: Int, share: Int, order: Int) =
        CategoryTemplate(key, CategoryKind.EXPENSE, name, label, "tabler:$icon", "#889096", b, flex, share, order, isStarter = true)

    private fun inc(key: String, name: String, order: Int) =
        CategoryTemplate(key, CategoryKind.INCOME, name, name, "tabler:wallet", "#889096", null, null, null, order, isStarter = true)

    val templates: List<CategoryTemplate> = listOf(
        tpl(
            "food",
            "Food",
            "Food",
            "utensils",
            Bucket.WANTS,
            4,
            40,
            1,
        ),
        tpl("groceries", "Groceries", "Grocery", "basket", Bucket.NEEDS, 3, 22, 2),
        tpl(
            "transport",
            "Transport",
            "Travel",
            "bus",
            Bucket.NEEDS,
            3,
            12,
            3,
        ),
        tpl("rent_housing", "Rent & Housing", "Rent", "home", Bucket.NEEDS, 1, 45, 4),
        tpl(
            "bills",
            "Bills & Utilities",
            "Bills",
            "bolt",
            Bucket.NEEDS,
            2,
            9,
            5,
        ),
        tpl("health", "Health", "Health", "heart", Bucket.NEEDS, 2, 6, 6),
        tpl(
            "personal_care",
            "Personal care",
            "Personal",
            "sparkles",
            Bucket.NEEDS,
            3,
            4,
            7,
        ),
        tpl("shopping", "Shopping", "Shopping", "cart", Bucket.WANTS, 4, 30, 8),
        tpl(
            "entertainment",
            "Entertainment",
            "Fun",
            "film",
            Bucket.WANTS,
            5,
            30,
            9,
        ),
        tpl("education", "Education", "Learn", "book", Bucket.NEEDS, 2, 2, 10),
        tpl(
            "emi_loans",
            "EMI & Loans",
            "EMI",
            "receipt",
            Bucket.DEBT,
            1,
            100,
            11,
        ),
        tpl("other", "Other", "Other", "dots", Bucket.NEEDS, 3, 2, 12),
        inc(
            "salary",
            "Salary",
            1,
        ),
        inc("freelance", "Freelance / Side", 2), inc("refund", "Refund", 3), inc("other_income", "Other income", 4),
    )

    private fun cat(t: CategoryTemplate, pinned: Boolean = false, archived: Boolean = false) = Category(
        id = "c-${t.key}", name = t.name, shortLabel = t.shortLabel, icon = t.icon, colour = t.colour, kind = t.kind, bucket = t.bucket,
        flexibility = t.flexibility, pinned = pinned, archived = archived, system = t.isSystem, templateKey = t.key, sortOrder = t.sortOrder,
    )

    private fun stats(n: Int, rupees: Long, last: String) = CategoryStats(n, Money.rupees(rupees), LocalDate.parse(last))

    /** The comp's Categories screen on 2026-08-11: twelve active expense categories with their usage. */
    val expenseCategories: List<CategoryWithStats> = templates.filter { it.kind == CategoryKind.EXPENSE }.map { t ->
        val s = when (t.key) {
            "food" -> stats(12, 3_330, "2026-08-10")
            "groceries" -> stats(4, 4_530, "2026-08-07")
            "transport" -> stats(5, 675, "2026-08-09")
            "rent_housing" -> stats(2, 11_800, "2026-07-28")
            "bills" -> stats(2, 2_270, "2026-07-30")
            "health" -> stats(1, 450, "2026-08-04")
            "personal_care" -> stats(2, 580, "2026-08-10")
            "shopping" -> stats(3, 4_549, "2026-08-08")
            "entertainment" -> stats(2, 1_199, "2026-08-06")
            else -> CategoryStats.NONE
        }
        CategoryWithStats(cat(t, pinned = t.key in CategoryTemplate.PINNED_KEYS, archived = false), s)
    }

    val incomeCategories: List<CategoryWithStats> = templates.filter { it.kind == CategoryKind.INCOME }.map {
        CategoryWithStats(
            cat(it, pinned = it.key == "salary"),
            if (it.key ==
                "salary"
            ) {
                stats(2, 52_500, "2026-07-28")
            } else {
                CategoryStats.NONE
            },
        )
    }
}

/**
 * 390x844dp phone frame (the comp's frame, 2x = 780x1688px) under the theme, with the comp's 36dp fake status bar as a
 * spacer so a rendered screen lines up with the cropped reference PNG.
 */
@Composable
fun PhoneFrame(content: @Composable () -> Unit) = PhoneFrameOfHeight(844.dp, content)

/** [PhoneFrame] at another height, for a screen that scrolls (a dialog with many fields) so a golden can show all of it. */
@Composable
fun PhoneFrameOfHeight(
    height: androidx.compose.ui.unit.Dp,
    content: @Composable () -> Unit,
) {
    PennyTheme(PreviewTheme.current) {
        ProvideIcons(DevIcons.resolver) {
            Column(Modifier.size(width = 390.dp, height = height).background(PennyTheme.colors.bg)) {
                Spacer(Modifier.fillMaxWidth().height(36.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            }
        }
    }
}

/** Test-only switch for the theme [PhoneFrame] renders in, so one screenshot test can be repeated per theme. */
object PreviewTheme {
    @Volatile var current: app.pennypulse.domain.theme.ThemeId = app.pennypulse.domain.theme.ThemeId.MIDNIGHT

    /** Runs [block] with [id] as the frame's theme, then restores the default. */
    fun <T> with(id: app.pennypulse.domain.theme.ThemeId, block: () -> T): T {
        current = id
        try {
            return block()
        } finally {
            current = app.pennypulse.domain.theme.ThemeId.MIDNIGHT
        }
    }
}
