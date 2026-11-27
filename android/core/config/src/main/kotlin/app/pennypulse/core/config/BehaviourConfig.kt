package app.pennypulse.core.config

import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.BehaviourRulesSource
import app.pennypulse.domain.behaviour.CoverageRules
import app.pennypulse.domain.behaviour.KindRules
import app.pennypulse.formats.ConfigPayload
import java.math.BigDecimal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The signed config's `behaviour` section (docs/formats/config.md). Missing or invalid values keep the LLD 23 defaults, key by key.
 * Shares are written as decimals in the config (0.5) and held as whole percents on the phone, so no floating point reaches the engine.
 */
object BehaviourConfig {
    private val TEMPLATE_KEY = Regex("[a-z][a-z0-9_]{0,39}")
    private const val MAX_DAYS = 366

    fun from(payload: ConfigPayload): BehaviourRules {
        val section = payload.behaviour as? JsonObject ?: return BehaviourRules()
        val defaults = BehaviourRules()
        return BehaviourRules(
            commitmentTemplates = templates(section["commitmentTemplates"]) ?: BehaviourRules.DEFAULT_COMMITMENT_TEMPLATES,
            coverage = coverage(section["coverage"] as? JsonObject, defaults.coverage),
            kinds = kinds(section["kinds"] as? JsonObject, defaults.kinds),
        )
    }

    private fun coverage(o: JsonObject?, d: CoverageRules): CoverageRules = if (o == null) {
        d
    } else {
        CoverageRules(
            minSharePct = o.share("minShare") ?: d.minSharePct,
            minObservedDays = o.days("minObservedDays") ?: d.minObservedDays,
            bracketLoggedSharePct = o.share("bracketLoggedShare14d") ?: d.bracketLoggedSharePct,
            bracketLookbackDays = d.bracketLookbackDays,
        )
    }

    private fun kinds(o: JsonObject?, d: KindRules): KindRules = if (o == null) {
        d
    } else {
        KindRules(
            gradualMinDays = o.days("gradualMinDays") ?: d.gradualMinDays,
            lumpyMaxDays = o.days("lumpyMaxDays") ?: d.lumpyMaxDays,
            lumpyTopTwoPct = o.share("lumpyTopTwoShare") ?: d.lumpyTopTwoPct,
            fixedMaxPayments = o.days("fixedMaxPayments") ?: d.fixedMaxPayments,
            fixedAmountBandPct = o.share("fixedAmountBand") ?: d.fixedAmountBandPct,
            tentativeFixedPct = o.share("tentativeFixedShare") ?: d.tentativeFixedPct,
            paceSlackTenths = o.int("paceSlackPoints", 0..100)?.times(10) ?: d.paceSlackTenths,
            earlyDays = o.days("earlyDays") ?: d.earlyDays,
            earlyMinPct = o.share("earlyMinShare") ?: d.earlyMinPct,
            weekendRatioPct = o.percent("weekendRatio", 100..1000) ?: d.weekendRatioPct,
            weekendPeriods = o.days("weekendPeriods") ?: d.weekendPeriods,
            gradualTemplates = templates(o["gradualTemplates"]) ?: d.gradualTemplates,
            lumpyTemplates = templates(o["lumpyTemplates"]) ?: d.lumpyTemplates,
        )
    }

    private fun templates(element: JsonElement?): Set<String>? = (element as? JsonArray)?.let { list ->
        list.map { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content }
            .takeIf { keys -> keys.all { it != null && TEMPLATE_KEY.matches(it) } }
            ?.filterNotNull()?.toSet()
    }

    private fun JsonObject.number(key: String): BigDecimal? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBigDecimalOrNull()

    private fun JsonObject.int(key: String, range: IntRange): Int? =
        number(key)?.let { runCatching { it.intValueExact() }.getOrNull() }?.takeIf { it in range }

    private fun JsonObject.days(key: String): Int? = int(key, 1..MAX_DAYS)

    /** A decimal like 1.3 as a whole percent (130), when exact. */
    private fun JsonObject.percent(key: String, range: IntRange): Int? =
        number(key)?.let { runCatching { it.movePointRight(2).intValueExact() }.getOrNull() }?.takeIf { it in range }

    /** A share between 0 and 1 (0.5) as a whole percent. */
    private fun JsonObject.share(key: String): Int? = percent(key, 0..100)
}

/** Reads the current verified config each time, so a newer config applies on the next board build. */
class ConfigBehaviourRules(private val repository: ConfigRepository) : BehaviourRulesSource {
    override fun rules(): BehaviourRules = BehaviourConfig.from(repository.config.value.payload)
}
