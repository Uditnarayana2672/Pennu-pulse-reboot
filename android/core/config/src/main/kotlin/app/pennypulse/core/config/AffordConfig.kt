package app.pennypulse.core.config

import app.pennypulse.domain.affordability.AffordRules
import app.pennypulse.domain.affordability.AffordRulesSource
import app.pennypulse.domain.affordability.ItemKind
import app.pennypulse.formats.ConfigPayload
import java.math.BigDecimal
import kotlinx.serialization.json.JsonArray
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
    private const val MAX_TENURE = 120
    private const val MAX_RATES = 5
    private const val MAX_ASKS = 10
    private const val MAX_CHANGES = 10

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
        return askCutLoan(
            section,
            guardAndEmi(
                section,
                d.copy(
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
                ),
            ),
        )
    }

    /** N19 guardrails and the EMI costing numbers. */
    private fun guardAndEmi(
        section: JsonObject,
        d: AffordRules,
    ): AffordRules {
        val guard = section.obj("guard")
        val load = guard.obj("debtLoad")
        val cost = guard.obj("emiCost")
        val rate = guard.obj("rate")
        val emi = section.obj("emi")
        val warn = rate.share("warn")
        val reject = rate.share("reject")
        // A warning line above the rejection line contradicts itself: both keep their defaults.
        val ratesOrdered = (warn ?: d.rateWarnBps) <= (reject ?: d.rateRejectBps)
        return d.copy(
            debtLoadWantsBps = load.share("wants") ?: d.debtLoadWantsBps,
            debtLoadNeedsBps = load.share("needs") ?: d.debtLoadNeedsBps,
            debtLoadEmergencyBps = load.share("emergency") ?: d.debtLoadEmergencyBps,
            emiCostWantsBps = cost.share("wants") ?: d.emiCostWantsBps,
            emiCostNeedsBps = cost.share("needs") ?: d.emiCostNeedsBps,
            rateWarnBps = if (ratesOrdered) warn ?: d.rateWarnBps else d.rateWarnBps,
            rateRejectBps = if (ratesOrdered) reject ?: d.rateRejectBps else d.rateRejectBps,
            tenureMonths = tenure(guard.obj("tenureByCategoryKind"), d.tenureMonths),
            emiDefaultFeeMinor = emi.rupees("defaultFee") ?: d.emiDefaultFeeMinor,
            gstBps = emi.share("gstRate") ?: d.gstBps,
            assumedCardRateBps = emi.share("assumedCardRate") ?: d.assumedCardRateBps,
            envelopeRatesBps = rates(emi?.get("envelopeRates")) ?: d.envelopeRatesBps,
        )
    }

    /** N12 and §7.3 asks, N27 cuts, §7.2 loans. */
    private fun askCutLoan(
        section: JsonObject,
        d: AffordRules,
    ): AffordRules {
        val voi = section.obj("ask").obj("voiRanges")
        val cut = section.obj("cut")
        val loan = section.obj("loan")
        return d.copy(
            maxAsks = section.int("maxAsks", 0..MAX_ASKS) ?: d.maxAsks,
            voiBalanceDownBps = voi.share("balance") ?: d.voiBalanceDownBps,
            voiIncomeBps = voi.share("income") ?: d.voiIncomeBps,
            voiIncomeDays = voi.int("incomeDays", 0..MAX_DAYS) ?: d.voiIncomeDays,
            voiFixedCostsUpBps = voi.share("fixedCosts") ?: d.voiFixedCostsUpBps,
            voiFirstEmiDays = voi.int("firstEmiDays", 0..MAX_DAYS) ?: d.voiFirstEmiDays,
            cutMaxShareBps = cut.share("maxShare")?.takeIf { it > 0 } ?: d.cutMaxShareBps,
            cutMaxChanges = cut.int("maxChanges", 1..MAX_CHANGES) ?: d.cutMaxChanges,
            loanDefaultFeeBps = loan.share("defaultFeeShare") ?: d.loanDefaultFeeBps,
            loanFloatingStressBps = loan.share("floatingStress") ?: d.loanFloatingStressBps,
        )
    }

    /** Months by item kind, key by key (`phone`, `laptop`, `two_wheeler`, `car`, `travel` and the rest of the kinds in lower case). */
    private fun tenure(
        o: JsonObject?,
        defaults: Map<ItemKind, Int>,
    ): Map<ItemKind, Int> =
        defaults.mapValues { (kind, months) -> o.int(kind.name.lowercase(), 1..MAX_TENURE) ?: months }

    /** One to five yearly rates as shares (0, 0.13, 0.18); one bad element keeps the default list. */
    private fun rates(element: kotlinx.serialization.json.JsonElement?): List<Int>? =
        (element as? JsonArray)?.takeIf { it.size in 1..MAX_RATES }?.map { e ->
            (e as? JsonPrimitive)?.takeIf {
                !it.isString
            }?.content?.toBigDecimalOrNull()?.let { runCatching { it.movePointRight(4).intValueExact() }.getOrNull() }?.takeIf {
                it in
                    0..10_000
            }
                ?: return null
        }

    private fun share(e: kotlinx.serialization.json.JsonElement): Int? =
        (e as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBigDecimalOrNull()
            ?.let { runCatching { it.movePointRight(4).intValueExact() }.getOrNull() }
            ?.takeIf { it in 0..10_000 }

    /** Rupees as a decimal (699 or 699.50) in minor units, between 0 and ₹1,00,000. */
    private fun JsonObject?.rupees(key: String): Long? =
        number(key)?.let { runCatching { it.movePointRight(2).longValueExact() }.getOrNull() }?.takeIf { it in 0L..10_000_000L }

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
