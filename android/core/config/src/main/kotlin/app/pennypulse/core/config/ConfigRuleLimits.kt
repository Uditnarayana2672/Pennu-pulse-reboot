package app.pennypulse.core.config

import app.pennypulse.domain.rules.BudgetWarningLimits
import app.pennypulse.domain.rules.MistakeCheckLimits
import app.pennypulse.domain.rules.RuleLimits
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * `limits.mistakeCheck` and `limits.budgetWarning` from the config in use (S4-C5). A missing or bad section, or a missing,
 * non-integer or non-positive field, falls back to the decided default (field by field for the mistake check), so a bad config
 * can never break a rule (P9-C5).
 */
@Singleton
class ConfigRuleLimits @Inject constructor(private val repository: ConfigRepository) :
    RuleLimits,
    BudgetWarningLimits {
    override fun mistakeCheck(): MistakeCheckLimits = parse(repository.now().payload.limits[MISTAKE_CHECK])

    override fun thresholds(): List<Int> = parseThresholds(repository.now().payload.limits[BUDGET_WARNING])

    companion object {
        const val MISTAKE_CHECK = "mistakeCheck"
        const val BUDGET_WARNING = "budgetWarning"
        private const val MAX_THRESHOLDS = 5
        private const val MAX_PERCENT = 1_000

        /** `{"thresholds": [80, 100]}`: one to five whole percentages from 1 to 1,000. Anything else keeps the default 80 and 100. */
        fun parseThresholds(section: JsonElement?): List<Int> {
            val raw = ((section as? JsonObject)?.get("thresholds") as? JsonArray)?.map { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.intOrNull }
            val valid = raw?.filterNotNull()?.takeIf {
                it.size == raw.size &&
                    it.isNotEmpty() &&
                    it.size <= MAX_THRESHOLDS &&
                    it.all { t -> t in 1..MAX_PERCENT }
            }
            return valid?.distinct()?.sorted() ?: BudgetWarningLimits.DEFAULT
        }

        fun parse(section: JsonElement?): MistakeCheckLimits {
            val d = MistakeCheckLimits()
            val o = section as? JsonObject ?: return d
            fun int(name: String, default: Int, max: Int = Int.MAX_VALUE) =
                ((o[name] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull)?.takeIf { it in 1..max } ?: default
            return MistakeCheckLimits(
                categoryMinEntries = int("categoryMinEntries", d.categoryMinEntries),
                categorySharePercent = int("categorySharePercent", d.categorySharePercent, max = 100),
                extraZeroMinEntries = int("extraZeroMinEntries", d.extraZeroMinEntries),
                extraZeroTolerancePercent = int("extraZeroTolerancePercent", d.extraZeroTolerancePercent, max = 100),
                keywordOutlierMinEntries = int("keywordOutlierMinEntries", d.keywordOutlierMinEntries),
                outlierSpreads = int("outlierSpreads", d.outlierSpreads),
                categoryOutlierMinEntries = int("categoryOutlierMinEntries", d.categoryOutlierMinEntries),
                categoryOutlierTimes = int("categoryOutlierTimes", d.categoryOutlierTimes),
            )
        }
    }
}
