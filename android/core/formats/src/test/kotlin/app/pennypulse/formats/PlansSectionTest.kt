package app.pennypulse.formats

import app.pennypulse.domain.result.PennyResult
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** The `plans` section of the signed config (S6-C12): what the phone may rely on and what it skips. */
class PlansSectionTest {
    private fun parse(json: String) = assertIs<PennyResult.Ok<ConfigPayload>>(ConfigPayloadParser.parse(json.toByteArray())).value

    private fun payload(plans: String) =
        """{"meta":{"schemaVersion":1,"configVersion":3,"channel":"test","issuedAt":"2026-11-20T00:00:00Z"},"features":{},"plans":$plans}"""

    @Test fun aPayloadTheRealServerBuiltIsRead() {
        val p = parse(File("src/test/resources/fixtures/config-plans-from-server.json").readText())
        val plans = p.plans!!
        assertEquals(2, plans.currentVersion)
        assertEquals(listOf(1, 2), plans.versions.map { it.version })
        assertTrue("cloud_allowance" in plans.order)
        val now = plans.versions.single { it.version == 2 }
        assertEquals(listOf("free", "pro", "max", "slm_pack"), now.plans.map { it.id })
        assertEquals(20, now.plans.first { it.id == "free" }.features.first { it.key == "cloud_allowance" }.limit)
        assertEquals(false, now.plans.first { it.id == "free" }.features.first { it.key == "sms_reader" }.enabled)
        assertEquals("pack", now.plans.first { it.id == "slm_pack" }.kind)
        assertEquals(
            10,
            plans.versions.single {
                it.version == 1
            }.plans.first { it.id == "free" }.features.first { it.key == "cloud_allowance" }.limit,
            "the older version a payer may hold",
        )
        assertEquals("""{"cloud_allowance":{"free":20,"pro":250,"max":300}}""", p.limits["planLimits"].toString())
    }

    @Test fun aFileWithoutPlansIsStillAGoodFile() =
        assertNull(parse("""{"meta":{"schemaVersion":1,"configVersion":3,"channel":"test","issuedAt":"2026-11-20T00:00:00Z"},"features":{}}""").plans)

    @Test fun aPlansSectionWhoseCurrentVersionIsMissingIsSkippedAndTheRestApplies() {
        val p = parse(payload("""{"currentVersion":9,"order":["a"],"versions":[{"version":1,"effectiveFrom":"x","plans":[]}]}"""))
        assertNull(p.plans)
        assertEquals(3, p.meta.configVersion)
    }

    @Test fun aBrokenPlansSectionIsSkipped() {
        assertNull(parse(payload(""""not an object"""")).plans)
        assertNull(parse(payload("""{"currentVersion":"two"}""")).plans)
    }

    @Test fun unknownFieldsAndFeaturesAreIgnoredNotFatal() {
        val p = parse(
            payload(
                """{"currentVersion":1,"order":["hologram"],"future":true,"versions":[{"version":1,"effectiveFrom":"2026-11-20T00:00:00Z","extra":1,""" +
                    """"plans":[{"id":"free","kind":"plan","order":1,"colour":"red","features":[{"key":"hologram","enabled":true,"limit":null,"x":1}]}]}]}""",
            ),
        )
        assertEquals("hologram", p.plans!!.versions.single().plans.single().features.single().key)
    }
}
