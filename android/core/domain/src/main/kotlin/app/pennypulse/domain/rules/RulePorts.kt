package app.pennypulse.domain.rules

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * `limits.mistakeCheck` in the signed config (LLD 06 §3, S4-C5). The defaults are the decided ones and are used whenever the
 * section or a field is missing or bad. Whole numbers only: no floating point near money (CLAUDE.md rule 2).
 */
data class MistakeCheckLimits(
    /** A: the keyword sat in one other category in at least [categorySharePercent] of at least [categoryMinEntries] past entries. */
    val categoryMinEntries: Int = 3,
    val categorySharePercent: Int = 70,
    /** B: amount ÷ 10 or ÷ 100 lands within [extraZeroTolerancePercent] of the keyword's median, with [extraZeroMinEntries] entries. */
    val extraZeroMinEntries: Int = 3,
    val extraZeroTolerancePercent: Int = 20,
    /** C: the amount is more than [outlierSpreads] spreads from the keyword's median, with [keywordOutlierMinEntries] entries. */
    val keywordOutlierMinEntries: Int = 3,
    val outlierSpreads: Int = 4,
    /** D (no note): at least [categoryOutlierTimes] times the category's median and [outlierSpreads] spreads away, [categoryOutlierMinEntries] entries. */
    val categoryOutlierMinEntries: Int = 5,
    val categoryOutlierTimes: Int = 5,
)

/** Port: the rule thresholds from the config the app is using now. */
fun interface RuleLimits {
    fun mistakeCheck(): MistakeCheckLimits
}

/** `limits.budgetWarning.thresholds` (S4-C2, PP-D78): the used-percentages that warn when a save crosses them. Default 80 and 100. */
fun interface BudgetWarningLimits {
    fun thresholds(): List<Int>

    companion object {
        val DEFAULT: List<Int> = listOf(80, 100)
    }
}

/**
 * A category's budget in the period of a saved expense, right after that save. [limitMinor] already includes what was carried in,
 * the same figure the save toast's "left" uses; [spentMinor] counts every live, non-excluded expense of the period, this one included.
 */
data class CategoryUse(val periodId: String, val categoryName: String, val limitMinor: Long, val spentMinor: Long)

/** Port: what the post-log rules read after a save. Null when the row is gone, is not a counted expense, or its category has no limit. */
fun interface PostLogReader {
    suspend fun categoryUseAfterSave(txnId: String): CategoryUse?
}

/** Port: crossings already warned about (`threshold_crossing`), so a warning never fires twice for a category, period and threshold (FC-41). */
fun interface ThresholdMemory {
    /** Records the crossing and returns true, or returns false when it was recorded before. One atomic step. */
    suspend fun claim(categoryId: String, periodId: String, threshold: Int, at: java.time.Instant): Boolean
}

/** How often this user put [keyword] under [categoryId] (`keyword_category_stat`). */
data class KeywordCategoryStat(val keyword: String, val categoryId: String, val count: Int, val lastSeenAt: String)

/** A robust centre and spread (recency-weighted median and median absolute deviation) over [count] entries. */
data class AmountStat(val medianMinor: Long, val spreadMinor: Long, val count: Int)

data class KeywordAmountStat(val keyword: String, val stat: AmountStat)

data class CategoryAmountStat(val categoryId: String, val stat: AmountStat)

/** Rows for the three stats tables. */
data class RuleStatsSnapshot(
    val keywordCategories: List<KeywordCategoryStat>,
    val keywordAmounts: List<KeywordAmountStat>,
    val categoryAmounts: List<CategoryAmountStat>,
)

/** One live expense row as the stats see it. [createdAt] is the stored ISO instant. */
data class StatSample(val id: String, val categoryId: String, val amountMinor: Long, val note: String?, val occurredOn: LocalDate, val createdAt: String)

/** Port: what the mistake check reads. Every call is an indexed lookup (LLD 06 §3, < 50 ms). */
interface RuleStatsReader {
    suspend fun keywordCategories(keywords: Collection<String>): List<KeywordCategoryStat>

    suspend fun keywordAmounts(keywords: Collection<String>): List<KeywordAmountStat>

    suspend fun categoryAmount(categoryId: String): AmountStat?

    /** The subset of [patternKeys] the user has already confirmed with "It's right". */
    suspend fun suppressed(patternKeys: Collection<String>): Set<String>
}

/** Port: where the stats updater reads history and writes the derived stats tables. Not a user write: the tables are rebuildable from txn. */
interface RuleStatsStore {
    /** Every live, non-transfer expense row with a category. */
    suspend fun expenseSamples(): List<StatSample>

    /** Replaces all three tables in one transaction. */
    suspend fun replaceAll(stats: RuleStatsSnapshot)

    /** Replaces the rows of [categoryId] and of [keywords] only, in one transaction. */
    suspend fun replace(categoryId: String, keywords: Set<String>, stats: RuleStatsSnapshot)
}

/** Port: rebuild the stats tables from txn from scratch, e.g. after a restore. */
fun interface RuleStatsRebuilder {
    suspend fun rebuild()
}

/** Settings → After you log → Quotes (S4-C8). */
enum class QuoteMode { ON, ENCOURAGING_ONLY, OFF }

/** The three "After you log" rows (S4-C8). Defaults: all on. */
data class AfterLogPrefs(val checkUnusualAmounts: Boolean = true, val quotes: QuoteMode = QuoteMode.ON, val insights: Boolean = true)

/** Port: the "After you log" settings, read by the rules and the logger. */
interface AfterLogPreferences {
    val prefs: Flow<AfterLogPrefs>
}
