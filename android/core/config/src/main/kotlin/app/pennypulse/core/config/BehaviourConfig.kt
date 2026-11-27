package app.pennypulse.core.config

import app.pennypulse.domain.behaviour.AddOnRules
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.behaviour.BehaviourRulesSource
import app.pennypulse.domain.behaviour.CoverageRules
import app.pennypulse.domain.behaviour.DriftRules
import app.pennypulse.domain.behaviour.ForecastRules
import app.pennypulse.domain.behaviour.KindRules
import app.pennypulse.domain.behaviour.OccasionRules
import app.pennypulse.domain.behaviour.RepaymentRules
import app.pennypulse.domain.behaviour.RoutineRules
import app.pennypulse.domain.behaviour.SmallLeakRules
import app.pennypulse.formats.ConfigPayload
import java.math.BigDecimal
import java.time.LocalTime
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
    private const val MAX_LEAK_MINOR = 10_000_000
    private const val MAX_WORD = 40

    fun from(payload: ConfigPayload): BehaviourRules {
        val section = payload.behaviour as? JsonObject ?: return BehaviourRules()
        val defaults = BehaviourRules()
        return BehaviourRules(
            commitmentTemplates = templates(section["commitmentTemplates"]) ?: BehaviourRules.DEFAULT_COMMITMENT_TEMPLATES,
            coverage = coverage(section["coverage"] as? JsonObject, defaults.coverage),
            kinds = kinds(section["kinds"] as? JsonObject, defaults.kinds),
            routine = routine(section.obj("routine"), defaults.routine),
            addOn = addOn(section.obj("addOn"), defaults.addOn),
            smallLeak = smallLeak(section.obj("smallLeak"), defaults.smallLeak),
            occasion = occasion(section.obj("occasion"), defaults.occasion),
            repayment = repayment(section.obj("repayment"), defaults.repayment),
            drift = drift(section.obj("drift"), defaults.drift),
            forecast = forecast(section.obj("forecast"), defaults.forecast),
            claimWords = claimWords(section.obj("claimGuard")),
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
            paceSlackTenths = o.int("paceSlackPoints", 0..100)?.times(10) ?: d.paceSlackTenths,
            earlyDays = o.days("earlyDays") ?: d.earlyDays,
            earlyMinPct = o.share("earlyMinShare") ?: d.earlyMinPct,
            weekendRatioPct = o.percent("weekendRatio", 100..1000) ?: d.weekendRatioPct,
            weekendPeriods = o.days("weekendPeriods") ?: d.weekendPeriods,
            gradualTemplates = templates(o["gradualTemplates"]) ?: d.gradualTemplates,
            lumpyTemplates = templates(o["lumpyTemplates"]) ?: d.lumpyTemplates,
            mixedTemplates = templates(o["mixedTemplates"]) ?: d.mixedTemplates,
        )
    }

    private fun routine(o: JsonObject?, d: RoutineRules): RoutineRules = if (o == null) {
        d
    } else {
        d.copy(
            windowDays = o.days("windowDays") ?: d.windowDays,
            minDays = o.days("minDays") ?: d.minDays,
            minSpanDays = o.days("minSpanDays") ?: d.minSpanDays,
            minWeeks = o.days("minWeeks") ?: d.minWeeks,
            burstMaxDays = o.days("burstMaxDays") ?: d.burstMaxDays,
            burstMinEntries = o.days("burstMinEntries") ?: d.burstMinEntries,
            describeMinDays = o.days("describeMinDays") ?: d.describeMinDays,
            timeMinDays = o.days("timeMinDays") ?: d.timeMinDays,
            timeHalfWindowMin = o.int("timeHalfWindowMin", 1..360) ?: d.timeHalfWindowMin,
            bimodalRatio = o.int("bimodalRatio", 2..100) ?: d.bimodalRatio,
            bimodalMinDays = o.days("bimodalMinDays") ?: d.bimodalMinDays,
            amountBandPct = o.int("amountBandPct", 1..100) ?: d.amountBandPct,
            weekdaySharePct = o.share("weekdayShare") ?: d.weekdaySharePct,
            minWeekendObserved = o.days("minWeekendObserved") ?: d.minWeekendObserved,
            dormantWeeks = o.days("dormantWeeks") ?: d.dormantWeeks,
        )
    }

    private fun addOn(o: JsonObject?, d: AddOnRules): AddOnRules = if (o == null) {
        d
    } else {
        AddOnRules(o.share("maxShareOfAnchor") ?: d.maxShareOfAnchorPct, o.days("minDays") ?: d.minDays)
    }

    private fun smallLeak(o: JsonObject?, d: SmallLeakRules): SmallLeakRules = if (o == null) {
        d
    } else {
        SmallLeakRules(
            o.int("maxMinor", 1..MAX_LEAK_MINOR)?.toLong() ?: d.maxMinor,
            o.share("maxBudgetShare") ?: d.maxBudgetSharePct,
        )
    }

    private fun occasion(o: JsonObject?, d: OccasionRules): OccasionRules = if (o == null) {
        d
    } else {
        d.copy(
            spikeFactor = o.int("spikeFactor", 2..100) ?: d.spikeFactor,
            spikePercentile = o.int("spikePercentile", 1..99) ?: d.spikePercentile,
            minCategoryEntries = o.days("minCategoryEntries") ?: d.minCategoryEntries,
            clusterDays = o.days("clusterDays") ?: d.clusterDays,
            clusterElevatedPct = o.percent("clusterElevatedFactor", 100..10_000) ?: d.clusterElevatedPct,
            sequenceHours = o.int("sequenceHours", 1..24) ?: d.sequenceHours,
            minComparable = o.days("minComparable") ?: d.minComparable,
        )
    }

    private fun repayment(o: JsonObject?, d: RepaymentRules): RepaymentRules = if (o == null) {
        d
    } else {
        RepaymentRules(o.days("windowDays") ?: d.windowDays, o.int("splitMaxN", 2..20) ?: d.splitMaxN)
    }

    private fun drift(o: JsonObject?, d: DriftRules): DriftRules = if (o == null) {
        d
    } else {
        d.copy(
            categoryPctPerPeriod = o.int("categoryPctPerPeriod", 1..1_000) ?: d.categoryPctPerPeriod,
            categoryPeriods = o.int("categoryPeriods", 2..3) ?: d.categoryPeriods,
            pricePct = o.int("pricePct", 1..1_000) ?: d.pricePct,
            priceMinEntries = o.days("priceMinEntries") ?: d.priceMinEntries,
            paydayDays = o.int("paydayDays", 1..31) ?: d.paydayDays,
            paydayFactorPct = o.percent("paydayFactor", 100..10_000) ?: d.paydayFactorPct,
            paydayPeriods = o.days("paydayPeriods") ?: d.paydayPeriods,
            lateNightFrom = o.clock("lateNightFrom") ?: d.lateNightFrom,
            lateNightTo = o.clock("lateNightTo") ?: d.lateNightTo,
            duplicateMinutes = o.int("duplicateMinutes", 1..60) ?: d.duplicateMinutes,
            periodStartDays = o.int("periodStartDays", 1..31) ?: d.periodStartDays,
            periodStartSharePct = o.share("periodStartShare") ?: d.periodStartSharePct,
            periodStartPeriods = o.days("periodStartPeriods") ?: d.periodStartPeriods,
        )
    }

    private fun forecast(o: JsonObject?, d: ForecastRules): ForecastRules = if (o == null) {
        d
    } else {
        ForecastRules(
            historyPeriods = o.int("historyPeriods", 1..3) ?: d.historyPeriods,
            minObservedDaysThisPeriod = o.days("minObservedDaysThisPeriod") ?: d.minObservedDaysThisPeriod,
            rangeWeeks = o.int("rangeWeeks", 2..8) ?: d.rangeWeeks,
            rangeMinWeekDays = o.int("rangeMinWeekDays", 1..7) ?: d.rangeMinWeekDays,
            habitSharePctOfExcess = o.share("habitShareOfExcess") ?: d.habitSharePctOfExcess,
            habitSharePctOfHeadroom = o.share("habitShareOfHeadroom") ?: d.habitSharePctOfHeadroom,
            protectedTemplates = templates(o["protectedTemplates"]) ?: d.protectedTemplates,
        )
    }

    /** `claimGuard.<language>.<kind>` lists of extra words. Only additions: the built-in lists stay. */
    private fun claimWords(o: JsonObject?): Map<String, Map<String, Set<String>>> = o.orEmpty().mapNotNull { (language, value) ->
        val kinds = (value as? JsonObject)?.mapNotNull { (kind, list) ->
            val words = (list as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf(JsonPrimitive::isString)?.content?.trim() }
                ?.filter { it.isNotEmpty() && it.length <= MAX_WORD }?.toSet()
            words?.takeIf { it.isNotEmpty() }?.let { kind to it }
        }?.toMap().orEmpty()
        if (kinds.isEmpty()) null else language to kinds
    }.toMap()

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun JsonObject.clock(key: String): LocalTime? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let {
        runCatching { LocalTime.parse(it) }.getOrNull()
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
