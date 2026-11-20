package app.pennypulse.core.config

import app.pennypulse.core.entitlements.EntitlementView
import app.pennypulse.core.entitlements.Grant
import app.pennypulse.core.entitlements.GrantSource
import app.pennypulse.core.entitlements.Standing
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test

/** The plans table is whatever the signed config says (S6-C12): an admin change moves it, nothing is hard-coded. */
class PlansProviderTest {
    private val kit = TestKit()
    private val clock = Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneOffset.UTC)

    @After fun cleanUp() = kit.close()

    private fun cell(key: String, enabled: Boolean = true, limit: Int? = null) = """{"key":"$key","enabled":$enabled,"limit":${limit ?: "null"}}"""

    private fun plan(id: String, order: Int, kind: String, vararg cells: String) = """{"id":"$id","kind":"$kind","order":$order,"features":[${cells.joinToString(
        ",",
    )}]}"""

    /** Version 1: Free 10 questions, SMS for Free. Version 2 (current): Free 20, no SMS for Free. */
    private fun plansJson(withAnnounced: Boolean = false): String {
        fun version(n: Int, free: Int, smsFree: Boolean, from: String) = """{"version":$n,"effectiveFrom":"$from","plans":[""" +
            plan("free", 1, "plan", cell("quotes"), cell("sms_reader", smsFree), cell("cloud_allowance", true, free)) + "," +
            plan("pro", 2, "plan", cell("quotes"), cell("sms_reader"), cell("cloud_allowance", true, 250)) + "," +
            plan("max", 3, "plan", cell("quotes"), cell("sms_reader"), cell("cloud_allowance", true, 300)) + "," +
            plan("slm_pack", 4, "pack", cell("slm_logging")) + "]}"
        val versions = listOf(version(1, 10, true, "2026-11-01T00:00:00Z"), version(2, 20, false, "2026-11-15T00:00:00Z")) +
            if (withAnnounced) listOf(version(3, 30, false, "2026-12-01T00:00:00Z")) else emptyList()
        return """{"currentVersion":2,"order":["quotes","sms_reader","cloud_allowance","hologram"],"versions":[${versions.joinToString(",")}]}"""
    }

    private suspend fun provider(
        view: EntitlementView = EntitlementView.NONE,
        packDecision: GateDecision = GateDecision.Locked,
        plans: String? = plansJson(),
    ): PlansProvider {
        val repo = kit.repository()
        val extra = if (plans == null) "" else ""","plans":$plans"""
        repo.accept(kit.signed(kit.payload(2).dropLast(1) + extra + "}"))
        val gate = FeatureGate { if (it == FeatureKeys.SLM_LOGGING) packDecision else GateDecision.Allowed }
        val refresher = ConfigRefresher(repo, kit.state, { _, _ -> HttpResult.NotModified }, "https://config.example/test.json", clock, ConfigLog { })
        return PlansProvider(repo, refresher, { view }, gate, clock)
    }

    private fun PlansModel.cell(key: String, plan: String) = rows.first { it.key == key }.cells.getValue(plan)

    @Test fun theTableFollowsTheAdminsColumnsRowsAndLimits() = runTest {
        val m = provider().model()
        assertTrue(m.available)
        assertEquals(listOf("free", "pro", "max"), m.columns)
        assertEquals(listOf("quotes", "sms_reader", "cloud_allowance"), m.rows.map { it.key }, "a key no plan has is not a row")
        assertEquals(PlanCell(true, 20), m.cell("cloud_allowance", "free"))
        assertEquals(PlanCell(true, 250), m.cell("cloud_allowance", "pro"))
        assertEquals(PlanCell(false, null), m.cell("sms_reader", "free"), "SMS reading is off for Free in the current version")
        assertEquals(PlanCell(true, null), m.cell("sms_reader", "max"))
        assertEquals("free", m.yourPlan)
    }

    @Test fun aPayerSeesTheirOwnPlanAsTheyBoughtItUntilItRenews() = runTest {
        val pro = EntitlementView(Standing.CURRENT, "pro", emptySet(), emptyList(), 1, Instant.parse("2026-12-20T00:00:00Z"))
        val m = provider(pro).model()
        assertEquals(PlanCell(true, 250), m.cell("cloud_allowance", "pro"))
        assertEquals(PlanCell(true, 20), m.cell("cloud_allowance", "free"), "other columns show what a new buyer gets")
        assertTrue(m.keepsEarlierFeatures)
        assertEquals(LocalDate.parse("2026-12-20"), m.renewsOn)
        assertEquals("pro", m.yourPlan)
    }

    @Test fun aFreeUserOnTheEarlierVersionSeesTheirOwnLimit() = runTest {
        val free = EntitlementView(Standing.CURRENT, "free", emptySet(), emptyList(), 1, null)
        val m = provider(free).model()
        assertEquals(PlanCell(true, 10), m.cell("cloud_allowance", "free"))
        assertEquals(PlanCell(true, null), m.cell("sms_reader", "free"))
        assertFalse(m.keepsEarlierFeatures, "Free simply moves at the next monthly reset")
    }

    @Test fun aPayerOnTheCurrentVersionHasNothingToExplain() = runTest {
        val pro = EntitlementView(Standing.CURRENT, "pro", emptySet(), emptyList(), 2, Instant.parse("2026-12-20T00:00:00Z"))
        assertFalse(provider(pro).model().keepsEarlierFeatures)
    }

    @Test fun anAnnouncedVersionIsMentionedWithItsDate() = runTest {
        val m = provider(plans = plansJson(withAnnounced = true)).model()
        assertEquals(LocalDate.parse("2026-12-01"), m.changeAnnouncedFor)
    }

    @Test fun nothingIsAnnouncedWhenEveryVersionHasAlreadyStarted() = runTest {
        assertEquals(null, provider().model().changeAnnouncedFor)
    }

    @Test fun aLapsedOrMissingTokenShowsTheCurrentMatrix() = runTest {
        val lapsed = EntitlementView(Standing.LAPSED, "free", emptySet(), emptyList(), 1, null)
        assertEquals(PlanCell(true, 20), provider(lapsed).model().cell("cloud_allowance", "free"))
    }

    @Test fun thePackIsForSaleOwnedOrHiddenByTheGate() = runTest {
        assertEquals(PackStatus.FOR_SALE, provider(packDecision = GateDecision.Locked).model().pack)
        assertEquals(PackStatus.OWNED, provider(packDecision = GateDecision.Allowed).model().pack)
        assertEquals(PackStatus.HIDDEN, provider(packDecision = GateDecision.Hidden).model().pack, "kill switch")
        assertEquals(PackStatus.HIDDEN, provider(packDecision = GateDecision.Unsupported).model().pack, "phone cannot run it")
        assertEquals(listOf("slm_logging"), provider().model().packFeatures)
    }

    @Test fun withoutAPlansSectionThereIsNothingTrueToShow() = runTest {
        val m = provider(plans = null).model()
        assertFalse(m.available)
        assertTrue(m.rows.isEmpty())
        assertEquals(PackStatus.HIDDEN, m.pack)
    }

    @Test fun aPaidPlanThatLapsedLooksFreeAgain() = runTest {
        val grants = listOf(Grant("quotes", GrantSource.PLAN, null, null))
        val view = EntitlementView(Standing.LAPSED, "free", emptySet(), grants, null, null)
        assertEquals("free", provider(view).model().yourPlan)
    }
}
