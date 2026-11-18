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

/** Port: the "After you log" settings, read by the rules and the logger, written by `set_preference` (S4-C8). */
interface AfterLogPreferences {
    val prefs: Flow<AfterLogPrefs>

    suspend fun set(prefs: AfterLogPrefs)
}

/** `limits.quotes` (S4-C5): when a situation matches. Whole numbers only. Defaults are the decided ones (S4-C2, Quote Engine.md). */
data class QuoteLimits(
    /** Big purchase: more than this many times the category's usual (median) amount. */
    val bigPurchaseTimes: Int = 3,
    /** Repeated small spending: at least [repeatCount] small entries in one category within [repeatDays] days. */
    val repeatCount: Int = 3,
    val repeatDays: Int = 7,
    /** A "small" entry is at most this percent of the category's usual amount. */
    val smallMaxPercentOfUsual: Int = 150,
    /** The "vs usual" situations wait for this many entries in the category (new users: Quote Engine.md, edge cases). */
    val minHistoryEntries: Int = 5,
    /** The same quote is not shown again within this many days. */
    val noRepeatDays: Int = 30,
    val streakMilestones: List<Int> = listOf(7, 14, 30, 60, 100, 200, 365),
)

/** `limits.insights` (S4-C5): when an insight has something true to say. */
data class InsightLimits(
    /** Budget pace waits until this many days of the period have gone, so the first days do not read as "ahead". */
    val paceMinElapsedDays: Int = 3,
    /** Spending within this many percentage points of the share of the period gone is "on pace". */
    val paceBandPercent: Int = 5,
    /** Repetition: this many entries in one category within [repetitionDays] days. */
    val repetitionMinCount: Int = 2,
    val repetitionDays: Int = 7,
    /** Compared with last month: the difference must be at least this much (minor units). */
    val lastMonthMinDifferenceMinor: Long = 10_000,
    val streakMinDays: Int = 3,
    /** Firsts wait until the period already holds this many other entries, so day one is not all "firsts". */
    val firstMinOtherEntries: Int = 3,
    val noSpendMinDays: Int = 2,
)

/** Port: the quote and insight thresholds from the config in use. */
interface PostLogLimits {
    fun quotes(): QuoteLimits

    fun insights(): InsightLimits
}

/** What the quote and insight rules know about a category (S4-C2). */
data class CategoryFact(val name: String, val essential: Boolean)

/** One live income or expense row as the rules see it (a transfer never is one). */
data class EntryFact(val categoryId: String?, val direction: app.pennypulse.domain.event.TxnDirection, val amountMinor: Long, val occurredOn: LocalDate)

/** The budget period a saved row sits in, and the one before it when there is one. */
data class PeriodFact(val startsOn: LocalDate, val endsOn: LocalDate, val previousStartsOn: LocalDate?, val previousEndsOn: LocalDate?)

/** Port: the history the quote and insight rules read after a save. Every call is a plain read; none writes. */
interface PostLogHistory {
    /** Null when the category is gone, which the rules treat as essential (FC-40: unknown is essential). */
    suspend fun category(categoryId: String): CategoryFact?

    /** Live income and expense rows with an occurred date from [from] to [to], both included. */
    suspend fun entries(from: LocalDate, to: LocalDate): List<EntryFact>

    suspend fun period(txnId: String): PeriodFact?

    /** The current streak of days logged, as Home shows it. */
    suspend fun streak(): Int

    /** How many days from [from] to [to] the user confirmed as "no spend". */
    suspend fun noSpendDays(from: LocalDate, to: LocalDate): Int
}
