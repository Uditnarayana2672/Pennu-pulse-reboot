package app.pennypulse.core.config

import app.pennypulse.domain.affordability.AffordRules
import app.pennypulse.domain.affordability.AffordRulesSource
import app.pennypulse.formats.ConfigPayload
import java.math.BigDecimal
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The signed config's `afford` section (LLD 24 §10, docs/formats/config.md). Missing or invalid values keep the LLD defaults, key by key.
 * Shares are written as decimals (0.25) and held as basis points, months as decimals (1.0) and held as tenths, so no floating point
 * reaches the engine.
 */
object AffordConfig {
    private const val MAX_DAYS = 366
    private const val MAX_MULTIPLE = 100

    fun from(payload: ConfigPayload): AffordRules {
        val section = payload.afford as? JsonObject ?: return AffordRules()
        val d = AffordRules()
        val tiers = section.obj("tiers")
        val fresh = section.obj("fresh")
        val horizon = section.obj("horizon")
        val spend = section.obj("spend")
        val cushion = section.obj("cushion")
        val stress = section.obj("stress")
        val min = horizon.int("minDays", 1..MAX_DAYS) ?: d.horizonMinDays
        val max = horizon.int("maxDays", 1..MAX_DAYS) ?: d.horizonMaxDays
        // A pair that contradicts itself is a bad pair: both keep their defaults.
        val ordered = min <= max
        return d.copy(
            t2BalanceShareBps = tiers.share("t2BalanceShare") ?: d.t2BalanceShareBps,
            t2IncomeShareBps = tiers.share("t2IncomeShare") ?: d.t2IncomeShareBps,
            balanceDays = fresh.int("balanceDays", 1..MAX_DAYS) ?: d.balanceDays,
            salaryDeltaBps = fresh.share("salaryDelta") ?: d.salaryDeltaBps,
            salaryDays = fresh.int("salaryDays", 1..MAX_DAYS) ?: d.salaryDays,
            commitmentsCheckIncomeShareBps = fresh.share("commitmentsCheckIncomeShare") ?: d.commitmentsCheckIncomeShareBps,
            gapIncomeShareBps = fresh.share("gapIncomeShare") ?: d.gapIncomeShareBps,
            horizonMinDays = if (ordered) min else d.horizonMinDays,
            horizonMaxDays = if (ordered) max else d.horizonMaxDays,
            spikeMultiple = spend.int("spikeMultiple", 1..MAX_MULTIPLE) ?: d.spikeMultiple,
            captureRateFloorBps = spend.share("captureRateFloor") ?: d.captureRateFloorBps,
            cushionDefaultMonthsTenths = cushion.tenths("defaultMonths") ?: d.cushionDefaultMonthsTenths,
            stressSalaryDelayDays = stress.int("salaryDelayDays", 0..MAX_DAYS) ?: d.stressSalaryDelayDays,
            stressEssentialUpliftBps = stress.share("essentialUplift") ?: d.stressEssentialUpliftBps,
        )
    }

    private fun JsonObject?.obj(key: String): JsonObject? = this?.get(key) as? JsonObject

    private fun JsonObject?.number(key: String): BigDecimal? = (this?.get(key) as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBigDecimalOrNull()

    private fun JsonObject?.int(
        key: String,
        range: IntRange,
    ): Int? = number(key)?.let { runCatching { it.intValueExact() }.getOrNull() }?.takeIf { it in range }

    /** A share between 0 and 1 (0.25) as basis points (2,500), when exact to four decimals. */
    private fun JsonObject?.share(key: String): Int? = number(key)?.let { runCatching { it.movePointRight(4).intValueExact() }.getOrNull() }?.takeIf {
        it in
            0..10_000
    }

    /** Months as tenths (1.5 becomes 15), between 0 and 12 months. */
    private fun JsonObject?.tenths(key: String): Int? = number(key)?.let { runCatching { it.movePointRight(1).intValueExact() }.getOrNull() }?.takeIf {
        it in
            0..120
    }
}

/** Reads the current verified config each time, so a newer config applies on the next evaluation. */
class ConfigAffordRules(private val repository: ConfigRepository) : AffordRulesSource {
    override fun rules(): AffordRules = AffordConfig.from(repository.config.value.payload)
}
