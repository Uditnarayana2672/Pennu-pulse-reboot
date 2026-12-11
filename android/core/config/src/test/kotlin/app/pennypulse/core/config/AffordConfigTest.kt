package app.pennypulse.core.config

import app.pennypulse.domain.affordability.AffordRules
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.formats.ConfigPayload
import app.pennypulse.formats.ConfigPayloadParser
import kotlin.test.assertEquals
import org.junit.Test

/** The `afford` section of the signed config (P19, LLD 24 §10, AF-C7): missing or invalid values keep the LLD defaults. */
class AffordConfigTest {
    private fun payload(afford: String?): ConfigPayload {
        val json = """{"meta":{"schemaVersion":1,"configVersion":9,"channel":"test","issuedAt":"2026-12-11T00:00:00Z"}${afford?.let {
            ""","afford":$it"""
        } ?: ""}}"""
        return (ConfigPayloadParser.parse(json.encodeToByteArray()) as PennyResult.Ok).value
    }

    @Test fun noSectionKeepsTheLldDefaults() {
        assertEquals(AffordRules(), AffordConfig.from(payload(null)))
        assertEquals(2_500, AffordRules().t2BalanceShareBps)
        assertEquals(90, AffordRules().horizonMinDays)
        assertEquals(365, AffordRules().horizonMaxDays)
        assertEquals(9_000, AffordRules().captureRateFloorBps)
        assertEquals(10, AffordRules().cushionDefaultMonthsTenths)
    }

    @Test fun valuesAreReadAsBasisPointsAndTenths() {
        val rules = AffordConfig.from(
            payload(
                """{"tiers":{"t2BalanceShare":0.3,"t2IncomeShare":0.45},"fresh":{"balanceDays":5,"salaryDelta":0.15,"salaryDays":45},""" +
                    """"horizon":{"minDays":60,"maxDays":300},"spend":{"spikeMultiple":4.0,"captureRateFloor":0.85},""" +
                    """"cushion":{"defaultMonths":1.5},"stress":{"salaryDelayDays":5,"essentialUplift":0.2}}""",
            ),
        )
        assertEquals(3_000, rules.t2BalanceShareBps)
        assertEquals(4_500, rules.t2IncomeShareBps)
        assertEquals(5, rules.balanceDays)
        assertEquals(1_500, rules.salaryDeltaBps)
        assertEquals(45, rules.salaryDays)
        assertEquals(60, rules.horizonMinDays)
        assertEquals(300, rules.horizonMaxDays)
        assertEquals(4, rules.spikeMultiple)
        assertEquals(8_500, rules.captureRateFloorBps)
        assertEquals(15, rules.cushionDefaultMonthsTenths)
        assertEquals(5, rules.stressSalaryDelayDays)
        assertEquals(2_000, rules.stressEssentialUpliftBps)
    }

    @Test fun eachBadKeyKeepsItsOwnDefaultAndNothingElse() {
        val rules = AffordConfig.from(
            payload("""{"tiers":{"t2BalanceShare":"lots","t2IncomeShare":0.4},"fresh":{"balanceDays":0,"salaryDays":30},"spend":{"captureRateFloor":1.5}}"""),
        )
        assertEquals(AffordRules().t2BalanceShareBps, rules.t2BalanceShareBps)
        assertEquals(4_000, rules.t2IncomeShareBps)
        assertEquals(AffordRules().balanceDays, rules.balanceDays)
        assertEquals(30, rules.salaryDays)
        assertEquals(AffordRules().captureRateFloorBps, rules.captureRateFloorBps)
    }

    @Test fun aSectionThatIsNotAnObjectKeepsTheDefaults() {
        assertEquals(AffordRules(), AffordConfig.from(payload("""["x"]""")))
        assertEquals(AffordRules(), AffordConfig.from(payload("""{"tiers":3}""")))
    }

    @Test fun aHorizonThatContradictsItselfKeepsBothDefaults() {
        val rules = AffordConfig.from(payload("""{"horizon":{"minDays":200,"maxDays":100}}"""))
        assertEquals(90, rules.horizonMinDays)
        assertEquals(365, rules.horizonMaxDays)
    }

    @Test fun moreThanFourDecimalsIsRejectedRatherThanRounded() {
        assertEquals(AffordRules().t2BalanceShareBps, AffordConfig.from(payload("""{"tiers":{"t2BalanceShare":0.123456}}""")).t2BalanceShareBps)
    }

    @Test fun theGuardrailsAreReadFromTheGuardAndEmiSections() {
        val rules = AffordConfig.from(
            payload(
                """{"guard":{"debtLoad":{"wants":0.25,"needs":0.35,"emergency":0.45},"emiCost":{"wants":0.04,"needs":0.1},""" +
                    """"rate":{"warn":0.15,"reject":0.2},"tenureByCategoryKind":{"phone":9,"laptop":15,"car":48}},""" +
                    """"emi":{"defaultFee":499.50,"gstRate":0.12,"assumedCardRate":0.18,"envelopeRates":[0,0.1]}}""",
            ),
        )
        assertEquals(2_500, rules.debtLoadWantsBps)
        assertEquals(3_500, rules.debtLoadNeedsBps)
        assertEquals(4_500, rules.debtLoadEmergencyBps)
        assertEquals(400, rules.emiCostWantsBps)
        assertEquals(1_000, rules.emiCostNeedsBps)
        assertEquals(1_500, rules.rateWarnBps)
        assertEquals(2_000, rules.rateRejectBps)
        assertEquals(9, rules.tenureMonths.getValue(app.pennypulse.domain.affordability.ItemKind.PHONE))
        assertEquals(15, rules.tenureMonths.getValue(app.pennypulse.domain.affordability.ItemKind.LAPTOP))
        assertEquals(48, rules.tenureMonths.getValue(app.pennypulse.domain.affordability.ItemKind.CAR))
        assertEquals(
            AffordRules.DEFAULT_TENURE.getValue(app.pennypulse.domain.affordability.ItemKind.TRAVEL),
            rules.tenureMonths.getValue(app.pennypulse.domain.affordability.ItemKind.TRAVEL),
        )
        assertEquals(49_950L, rules.emiDefaultFeeMinor)
        assertEquals(1_200, rules.gstBps)
        assertEquals(1_800, rules.assumedCardRateBps)
        assertEquals(listOf(0, 1_000), rules.envelopeRatesBps)
    }

    @Test fun aWarningLineAboveTheRejectionLineKeepsBothDefaults() {
        val rules = AffordConfig.from(payload("""{"guard":{"rate":{"warn":0.3,"reject":0.2}}}"""))
        assertEquals(1_800, rules.rateWarnBps)
        assertEquals(2_400, rules.rateRejectBps)
    }

    @Test fun aBadEnvelopeListOrFeeKeepsTheDefaults() {
        val rules = AffordConfig.from(payload("""{"emi":{"defaultFee":"free","envelopeRates":[0,"x"]}}"""))
        assertEquals(AffordRules().emiDefaultFeeMinor, rules.emiDefaultFeeMinor)
        assertEquals(AffordRules().envelopeRatesBps, rules.envelopeRatesBps)
    }

    @Test fun theAskCutAndLoanKeysAreRead() {
        val rules = AffordConfig.from(
            payload(
                """{"maxAsks":2,"ask":{"voiRanges":{"balance":0.3,"income":0.05,"incomeDays":5,"fixedCosts":0.1,"firstEmiDays":20}},""" +
                    """"cut":{"maxShare":0.4,"maxChanges":2},"loan":{"defaultFeeShare":0.02,"floatingStress":0.015}}""",
            ),
        )
        assertEquals(2, rules.maxAsks)
        assertEquals(3_000, rules.voiBalanceDownBps)
        assertEquals(500, rules.voiIncomeBps)
        assertEquals(5, rules.voiIncomeDays)
        assertEquals(1_000, rules.voiFixedCostsUpBps)
        assertEquals(20, rules.voiFirstEmiDays)
        assertEquals(4_000, rules.cutMaxShareBps)
        assertEquals(2, rules.cutMaxChanges)
        assertEquals(200, rules.loanDefaultFeeBps)
        assertEquals(150, rules.loanFloatingStressBps)
    }

    @Test fun badAskAndCutValuesKeepTheirDefaults() {
        val rules = AffordConfig.from(payload("""{"maxAsks":99,"cut":{"maxShare":0,"maxChanges":0},"ask":{"voiRanges":{"incomeDays":-1}}}"""))
        val d = AffordRules()
        assertEquals(d.maxAsks, rules.maxAsks)
        assertEquals(d.cutMaxShareBps, rules.cutMaxShareBps)
        assertEquals(d.cutMaxChanges, rules.cutMaxChanges)
        assertEquals(d.voiIncomeDays, rules.voiIncomeDays)
    }
}
