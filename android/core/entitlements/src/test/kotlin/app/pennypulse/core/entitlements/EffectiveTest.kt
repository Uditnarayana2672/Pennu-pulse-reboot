package app.pennypulse.core.entitlements

import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class EffectiveTest {
    private fun entitlement(grants: List<Grant>, packs: Set<String> = emptySet(), serverTime: java.time.Instant = T0) = Entitlement(
        sid = SID,
        plan = "pro",
        packs = packs,
        grants = grants,
        matrixVersion = 3,
        validUntil = serverTime.plusDays(30),
        offlineGraceUntil = serverTime.plusDays(7),
        serverTime = serverTime,
    )

    // ------------------------------------------------------------------ precedence
    @Test fun override_campaign_plan_pack_in_that_order() {
        val all = listOf(
            grant("k", GrantSource.PACK, 4),
            grant("k", GrantSource.PLAN, 3),
            grant("k", GrantSource.CAMPAIGN, 2),
            grant("k", GrantSource.OVERRIDE, 1),
        )
        assertEquals(1, all.pick("k")?.limit)
        assertEquals(2, all.filterNot { it.source == GrantSource.OVERRIDE }.pick("k")?.limit)
        assertEquals(3, all.filter { it.source == GrantSource.PLAN || it.source == GrantSource.PACK }.pick("k")?.limit)
        assertEquals(4, all.filter { it.source == GrantSource.PACK }.pick("k")?.limit)
        assertNull(emptyList<Grant>().pick("k"))
        assertNull(all.pick("other"))
    }

    // ------------------------------------------------------------------ the states
    @Test fun withinTheGraceEverythingTheServerGrantedIsHonoured() {
        val e = entitlement(listOf(grant("cloud_allowance", GrantSource.PLAN, 250), grant("slm_logging", GrantSource.PACK))).effective(T0.plusDays(3))
        assertEquals(Standing.CURRENT, e.standing)
        assertEquals("pro", e.plan)
        assertEquals(2, e.grants.size)
        assertEquals(T0.plusDays(30), e.planValidUntil)
    }

    @Test fun aPlanGrantSurvivesTheEndOfThePaidPeriodUntilTheGraceEnds() {
        // renewed while offline: the phone has not heard yet, so features must not switch off on the renewal date
        val e = entitlement(listOf(grant("voice_cloud", GrantSource.PLAN, until = T0.plusDays(2)))).effective(T0.plusDays(5))
        assertEquals(1, e.grants.size)
    }

    @Test fun anOverrideOrCampaignEndsAtItsOwnExpiry() {
        val e = entitlement(
            listOf(
                grant("a", GrantSource.OVERRIDE, until = T0.plusDays(2)),
                grant("b", GrantSource.CAMPAIGN, until = T0.plusDays(6)),
                grant("c", GrantSource.OVERRIDE),
            ),
        ).effective(T0.plusDays(3))
        assertEquals(listOf("b", "c"), e.grants.map { it.key })
    }

    @Test fun whenTheOfflineGraceIsOverPaidFeaturesRevertToFreeButTheLifetimePackStays() {
        val e = entitlement(
            listOf(grant("cloud_allowance", GrantSource.PLAN, 250), grant("voice_cloud", GrantSource.CAMPAIGN), grant("slm_logging", GrantSource.PACK)),
            packs = setOf("slm_pack"),
        ).effective(T0.plusDays(7))
        assertEquals(Standing.LAPSED, e.standing)
        assertEquals("free", e.plan)
        assertEquals(listOf("slm_logging"), e.grants.map { it.key }, "a bought local model is never taken away (never lock users out)")
        assertEquals(setOf("slm_pack"), e.packs)
        assertNull(e.planValidUntil)
    }

    @Test fun theBoundaryIsExactlyTheGraceInstant() {
        val e = entitlement(listOf(grant("a", GrantSource.PLAN)))
        assertEquals(Standing.CURRENT, e.effective(T0.plusDays(7).minusMillis(1)).standing)
        assertEquals(Standing.LAPSED, e.effective(T0.plusDays(7)).standing)
    }

    @Test fun noEntitlementIsTheFreePlanWithNothingGranted() {
        assertEquals(Standing.NONE, EntitlementView.NONE.standing)
        assertTrue(EntitlementView.NONE.grants.isEmpty())
        assertNotNull(EntitlementView.NONE.plan)
        assertEquals("free", EntitlementView.NONE.plan)
        assertEquals(Duration.ofDays(7), Duration.between(T0, T0.plusDays(7)))
    }
}
