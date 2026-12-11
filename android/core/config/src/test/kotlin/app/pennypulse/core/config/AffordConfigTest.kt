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
}
