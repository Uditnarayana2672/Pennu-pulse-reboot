package app.pennypulse.core.config

import app.pennypulse.domain.rules.MistakeCheckLimits
import app.pennypulse.domain.rules.RuleLimits
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * `limits.mistakeCheck` from the config in use (S4-C5). A missing or bad section, or a missing, non-integer or non-positive field,
 * falls back to the decided default for that field only, so a bad config can never break the check (P9-C5).
 */
@Singleton
class ConfigRuleLimits @Inject constructor(private val repository: ConfigRepository) : RuleLimits {
    override fun mistakeCheck(): MistakeCheckLimits = parse(repository.now().payload.limits[MISTAKE_CHECK])

    companion object {
        const val MISTAKE_CHECK = "mistakeCheck"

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
