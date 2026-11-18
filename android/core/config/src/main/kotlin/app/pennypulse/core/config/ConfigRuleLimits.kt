package app.pennypulse.core.config

import app.pennypulse.domain.rules.BudgetWarningLimits
import app.pennypulse.domain.rules.InsightLimits
import app.pennypulse.domain.rules.MistakeCheckLimits
import app.pennypulse.domain.rules.PostLogLimits
import app.pennypulse.domain.rules.QuoteLimits
import app.pennypulse.domain.rules.RuleLimits
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * `limits.mistakeCheck`, `limits.budgetWarning`, `limits.quotes` and `limits.insights` from the config in use (S4-C5). A missing or
 * bad section, or a missing, non-integer or out-of-range field, falls back to the decided default (field by field), so a bad config
 * can never break a rule (P9-C5).
 */
@Singleton
class ConfigRuleLimits @Inject constructor(private val repository: ConfigRepository) :
    RuleLimits,
    BudgetWarningLimits,
    PostLogLimits {
    private fun section(name: String): JsonElement? = repository.now().payload.limits[name]

    override fun mistakeCheck(): MistakeCheckLimits = parse(section(MISTAKE_CHECK))

    override fun thresholds(): List<Int> = parseThresholds(section(BUDGET_WARNING))

    override fun quotes(): QuoteLimits = parseQuotes(section(QUOTES))

    override fun insights(): InsightLimits = parseInsights(section(INSIGHTS))

    companion object {
        const val MISTAKE_CHECK = "mistakeCheck"
        const val BUDGET_WARNING = "budgetWarning"
        const val QUOTES = "quotes"
        const val INSIGHTS = "insights"
        private const val MAX_LIST = 20
        private const val MAX_PERCENT = 1_000
        private const val MAX_DAYS = 3_650

        private fun JsonObject.int(name: String, default: Int, max: Int = Int.MAX_VALUE): Int =
            ((this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull)?.takeIf { it in 1..max } ?: default

        private fun JsonObject.long(name: String, default: Long): Long =
            ((this[name] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull)?.takeIf { it > 0 } ?: default

        /** A list of whole numbers from 1 to [max], at most [limit] of them; one bad entry or an empty list keeps [default]. */
        private fun JsonObject.ints(name: String, default: List<Int>, max: Int, limit: Int): List<Int> {
            val raw = (this[name] as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.intOrNull } ?: return default
            val valid = raw.filterNotNull()
            val ok = valid.size == raw.size && valid.isNotEmpty() && valid.size <= limit && valid.all { it in 1..max }
            return if (ok) valid.distinct().sorted() else default
        }

        fun parse(section: JsonElement?): MistakeCheckLimits {
            val d = MistakeCheckLimits()
            val o = section as? JsonObject ?: return d
            return MistakeCheckLimits(
                categoryMinEntries = o.int("categoryMinEntries", d.categoryMinEntries),
                categorySharePercent = o.int("categorySharePercent", d.categorySharePercent, max = 100),
                extraZeroMinEntries = o.int("extraZeroMinEntries", d.extraZeroMinEntries),
                extraZeroTolerancePercent = o.int("extraZeroTolerancePercent", d.extraZeroTolerancePercent, max = 100),
                keywordOutlierMinEntries = o.int("keywordOutlierMinEntries", d.keywordOutlierMinEntries),
                outlierSpreads = o.int("outlierSpreads", d.outlierSpreads),
                categoryOutlierMinEntries = o.int("categoryOutlierMinEntries", d.categoryOutlierMinEntries),
                categoryOutlierTimes = o.int("categoryOutlierTimes", d.categoryOutlierTimes),
            )
        }

        /** `{"thresholds": [80, 100]}`: one to five whole percentages from 1 to 1,000. Anything else keeps the default 80 and 100. */
        fun parseThresholds(section: JsonElement?): List<Int> =
            (section as? JsonObject)?.ints("thresholds", BudgetWarningLimits.DEFAULT, MAX_PERCENT, limit = 5) ?: BudgetWarningLimits.DEFAULT

        fun parseQuotes(section: JsonElement?): QuoteLimits {
            val d = QuoteLimits()
            val o = section as? JsonObject ?: return d
            return QuoteLimits(
                bigPurchaseTimes = o.int("bigPurchaseTimes", d.bigPurchaseTimes, MAX_DAYS),
                repeatCount = o.int("repeatCount", d.repeatCount, MAX_DAYS),
                repeatDays = o.int("repeatDays", d.repeatDays, MAX_DAYS),
                smallMaxPercentOfUsual = o.int("smallMaxPercentOfUsual", d.smallMaxPercentOfUsual, MAX_DAYS),
                minHistoryEntries = o.int("minHistoryEntries", d.minHistoryEntries, MAX_DAYS),
                noRepeatDays = o.int("noRepeatDays", d.noRepeatDays, MAX_DAYS),
                streakMilestones = o.ints("streakMilestones", d.streakMilestones, MAX_DAYS, MAX_LIST),
            )
        }

        fun parseInsights(section: JsonElement?): InsightLimits {
            val d = InsightLimits()
            val o = section as? JsonObject ?: return d
            return InsightLimits(
                paceMinElapsedDays = o.int("paceMinElapsedDays", d.paceMinElapsedDays, MAX_DAYS),
                paceBandPercent = o.int("paceBandPercent", d.paceBandPercent, MAX_PERCENT),
                repetitionMinCount = o.int("repetitionMinCount", d.repetitionMinCount, MAX_DAYS),
                repetitionDays = o.int("repetitionDays", d.repetitionDays, MAX_DAYS),
                lastMonthMinDifferenceMinor = o.long("lastMonthMinDifferenceMinor", d.lastMonthMinDifferenceMinor),
                streakMinDays = o.int("streakMinDays", d.streakMinDays, MAX_DAYS),
                firstMinOtherEntries = o.int("firstMinOtherEntries", d.firstMinOtherEntries, MAX_DAYS),
                noSpendMinDays = o.int("noSpendMinDays", d.noSpendMinDays, MAX_DAYS),
            )
        }
    }
}
