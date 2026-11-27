package app.pennypulse.core.config

import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.formats.ConfigMeta
import app.pennypulse.formats.ConfigPayload
import app.pennypulse.formats.ConfigPayloadParser
import app.pennypulse.formats.FormatJson
import kotlin.test.assertEquals
import org.junit.Test

/** The `behaviour` section of the signed config (P17, LLD 23 S11-C7): missing or invalid values keep the LLD defaults. */
class BehaviourConfigTest {
    private fun payload(behaviour: String?): ConfigPayload {
        val json = """{"meta":{"schemaVersion":1,"configVersion":9,"channel":"test","issuedAt":"2026-11-27T00:00:00Z"}${behaviour?.let {
            ""","behaviour":$it"""
        } ?: ""}}"""
        return (ConfigPayloadParser.parse(json.encodeToByteArray()) as PennyResult.Ok).value
    }

    @Test fun noSectionKeepsTheDefaults() {
        assertEquals(BehaviourRules(), BehaviourConfig.from(payload(null)))
    }

    @Test fun theCommitmentListCanBeEdited() {
        val rules = BehaviourConfig.from(payload("""{"commitmentTemplates":["emi_loans","rent_housing"]}"""))
        assertEquals(setOf("emi_loans", "rent_housing"), rules.commitmentTemplates)
    }

    @Test fun aBadListKeepsTheDefaultsRatherThanDroppingCommitments() {
        assertEquals(
            BehaviourRules.DEFAULT_COMMITMENT_TEMPLATES,
            BehaviourConfig.from(payload("""{"commitmentTemplates":["emi_loans", 3]}""")).commitmentTemplates,
        )
        assertEquals(BehaviourRules.DEFAULT_COMMITMENT_TEMPLATES, BehaviourConfig.from(payload("""{"commitmentTemplates":"emi_loans"}""")).commitmentTemplates)
        assertEquals(BehaviourRules.DEFAULT_COMMITMENT_TEMPLATES, BehaviourConfig.from(payload("""["x"]""")).commitmentTemplates)
    }

    @Test fun thePayloadCarriesTheSectionAsIs() {
        val parsed = payload("""{"commitmentTemplates":["bills"]}""")
        assertEquals(FormatJson.parseToJsonElement("""{"commitmentTemplates":["bills"]}"""), parsed.behaviour)
        assertEquals(ConfigMeta::class, parsed.meta::class)
    }
}
