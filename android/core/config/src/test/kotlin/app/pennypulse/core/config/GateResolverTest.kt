package app.pennypulse.core.config

import app.pennypulse.core.entitlements.EntitlementView
import app.pennypulse.core.entitlements.Grant
import app.pennypulse.core.entitlements.GrantSource
import app.pennypulse.core.entitlements.Standing
import app.pennypulse.core.entitlements.Usage
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test

/** LLD 05 §2 as a table: kill switch -> device -> override -> campaign -> plan/pack -> limit. Written from the LLD, not from the code. */
class GateResolverTest {
    private val today = LocalDate.parse("2026-11-20")
    private val dec1 = LocalDate.parse("2026-12-01")

    private val freeConfig = GateConfig(
        killSwitches = emptyMap(),
        features = mapOf(
            FeatureKeys.INSIGHTS to listOf("free", "pro"),
            FeatureKeys.CLOUD_ALLOWANCE to listOf("free", "pro"),
            FeatureKeys.WORKFLOWS to listOf("free", "pro"),
            FeatureKeys.OPEN_LOOP to listOf("free", "pro"),
            FeatureKeys.VOICE_CLOUD to listOf("pro"),
            FeatureKeys.SLM_LOGGING to listOf("slm_pack"),
        ),
        planLimits = mapOf(FeatureKeys.CLOUD_ALLOWANCE to mapOf("free" to 10, "pro" to 250)),
    )

    private fun g(key: String, source: GrantSource, limit: Int? = null) = Grant(key, source, limit, null)

    private fun view(standing: Standing = Standing.CURRENT, vararg grants: Grant) =
        EntitlementView(standing, "pro", emptySet(), grants.toList(), 1, null)

    private fun decide(
        key: String,
        entitlement: EntitlementView = EntitlementView.NONE,
        config: GateConfig = freeConfig,
        usage: Usage? = null,
        canRunModel: Boolean = true,
        on: LocalDate = today,
    ) = GateResolver.resolve(key, config, entitlement, usage, canRunModel, on)

    // ------------------------------------------------------------------ always allowed, unknown, kill switch
    @Test fun screensAllAndReadsBasicAreAlwaysAllowedWhateverElseSaysSo() {
        val killed = freeConfig.copy(killSwitches = mapOf(FeatureKeys.SCREENS_ALL to true, FeatureKeys.READS_BASIC to true), features = emptyMap())
        listOf(FeatureKeys.SCREENS_ALL, FeatureKeys.READS_BASIC).forEach {
            assertEquals(GateDecision.Allowed, decide(it, config = killed, canRunModel = false))
        }
    }

    @Test fun aKeyWeDoNotKnowHasNoEntryPoint() = assertEquals(GateDecision.Hidden, decide("hologram"))

    @Test fun aKillSwitchBeatsEverythingElseIncludingAnOverride() {
        val killed = freeConfig.copy(killSwitches = mapOf(FeatureKeys.VOICE_CLOUD to true))
        val withOverride = view(Standing.CURRENT, g(FeatureKeys.VOICE_CLOUD, GrantSource.OVERRIDE))
        assertEquals(GateDecision.Hidden, decide(FeatureKeys.VOICE_CLOUD, withOverride, killed))
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.VOICE_CLOUD, withOverride), "without the kill switch the override works")
    }

    @Test fun aKillSwitchSetToFalseDoesNothing() {
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.INSIGHTS, config = freeConfig.copy(killSwitches = mapOf(FeatureKeys.INSIGHTS to false))))
    }

    // ------------------------------------------------------------------ device capability
    @Test fun theLocalModelIsUnsupportedOnAPhoneThatCannotRunItEvenWithThePackBought() {
        val pack = view(Standing.CURRENT, g(FeatureKeys.SLM_LOGGING, GrantSource.PACK))
        assertEquals(GateDecision.Unsupported, decide(FeatureKeys.SLM_LOGGING, pack, canRunModel = false))
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.SLM_LOGGING, pack, canRunModel = true))
    }

    @Test fun aKillSwitchStillWinsOverTheDeviceCheck() {
        val killed = freeConfig.copy(killSwitches = mapOf(FeatureKeys.SLM_LOGGING to true))
        assertEquals(GateDecision.Hidden, decide(FeatureKeys.SLM_LOGGING, config = killed, canRunModel = false))
    }

    @Test fun withoutThePackTheLocalModelIsLockedOnACapablePhone() {
        assertEquals(GateDecision.Locked, decide(FeatureKeys.SLM_LOGGING, view(Standing.CURRENT)))
        assertEquals(GateDecision.Locked, decide(FeatureKeys.SLM_LOGGING), "signed out: the config lists only the pack")
    }

    // ------------------------------------------------------------------ override -> campaign -> plan -> pack
    @Test fun anOverrideCampaignAndPlanDecideInThatOrderIncludingTheLimit() {
        val all = listOf(
            g(FeatureKeys.CLOUD_ALLOWANCE, GrantSource.PLAN, 250),
            g(FeatureKeys.CLOUD_ALLOWANCE, GrantSource.CAMPAIGN, 300),
            g(FeatureKeys.CLOUD_ALLOWANCE, GrantSource.OVERRIDE, 400),
        )
        val used = Usage(280, 400, dec1)
        fun with(vararg grants: Grant) = view(Standing.CURRENT, *grants)
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.CLOUD_ALLOWANCE, with(*all.toTypedArray()), usage = used), "override 400: 280 used is fine")
        assertEquals(GateDecision.LimitReached(280, 250, dec1), decide(FeatureKeys.CLOUD_ALLOWANCE, with(all[0]), usage = used), "plan 250: 280 used is over")
        assertEquals(GateDecision.LimitReached(280, 250, dec1), decide(FeatureKeys.CLOUD_ALLOWANCE, with(all[0], all[1].copy(limit = 250)), usage = used))
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.CLOUD_ALLOWANCE, with(all[0], all[1]), usage = used), "campaign 300 beats plan 250")
    }

    @Test fun aCampaignCanGiveAFeatureTheFreePlanLacks() {
        assertEquals(GateDecision.Locked, decide(FeatureKeys.VOICE_CLOUD, view(Standing.CURRENT)))
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.VOICE_CLOUD, view(Standing.CURRENT, g(FeatureKeys.VOICE_CLOUD, GrantSource.CAMPAIGN))))
    }

    @Test fun aKeyNotInAFreshTokenIsLockedEvenIfTheConfigListsFree() {
        // the user's own matrix version is authoritative while the token is current
        assertEquals(GateDecision.Locked, decide(FeatureKeys.INSIGHTS, view(Standing.CURRENT)))
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.INSIGHTS, view(Standing.CURRENT, g(FeatureKeys.INSIGHTS, GrantSource.PLAN))))
    }

    // ------------------------------------------------------------------ no fresh token: Free from the signed config
    @Test fun signedOutOrLapsedPhonesGetTheFreePlanOfTheSignedConfig() {
        for (standing in listOf(Standing.NONE, Standing.LAPSED)) {
            val v = EntitlementView(standing, "free", emptySet(), emptyList(), null, null)
            assertEquals(GateDecision.Allowed, decide(FeatureKeys.INSIGHTS, v), "$standing")
            assertEquals(GateDecision.Locked, decide(FeatureKeys.VOICE_CLOUD, v), "pro only: $standing")
        }
    }

    @Test fun aLapsedPhoneStillHonoursTheLifetimePack() {
        val lapsed = EntitlementView(Standing.LAPSED, "free", setOf("slm_pack"), listOf(g(FeatureKeys.SLM_LOGGING, GrantSource.PACK)), 1, null)
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.SLM_LOGGING, lapsed))
        assertEquals(GateDecision.Locked, decide(FeatureKeys.VOICE_CLOUD, lapsed), "the plan's features went back to Free")
    }

    // ------------------------------------------------------------------ limits and the monthly reset
    @Test fun theSharedPoolLimitsQuestionsAndTypedLoggingForFree() {
        val free = EntitlementView.NONE
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.OPEN_LOOP, free, usage = Usage(9, 10, dec1)))
        assertEquals(GateDecision.LimitReached(10, 10, dec1), decide(FeatureKeys.OPEN_LOOP, free, usage = Usage(10, 10, dec1)))
        assertEquals(GateDecision.LimitReached(10, 10, dec1), decide(FeatureKeys.WORKFLOWS, free, usage = Usage(10, 10, dec1)))
        assertEquals(GateDecision.LimitReached(10, 10, dec1), decide(FeatureKeys.CLOUD_ALLOWANCE, free, usage = Usage(10, 10, dec1)))
    }

    @Test fun readsAndOtherFeaturesAreNeverStoppedByTheAllowance() {
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.INSIGHTS, usage = Usage(10, 10, dec1)))
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.READS_BASIC, usage = Usage(10, 10, dec1)))
    }

    @Test fun aPooledFeatureNeedsThePoolToBePartOfThePlan() {
        val noCloud = freeConfig.copy(features = freeConfig.features - FeatureKeys.CLOUD_ALLOWANCE)
        assertEquals(GateDecision.Locked, decide(FeatureKeys.OPEN_LOOP, config = noCloud))
    }

    @Test fun theNewMonthStartsAtZeroWithoutWaitingForTheServer() {
        val old = Usage(10, 10, dec1)
        assertEquals(GateDecision.LimitReached(10, 10, dec1), decide(FeatureKeys.OPEN_LOOP, usage = old, on = LocalDate.parse("2026-11-30")))
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.OPEN_LOOP, usage = old, on = dec1), "the 1st: the allowance is back")
    }

    @Test fun anUnlimitedPlanIsNeverLimited() {
        val max = view(Standing.CURRENT, g(FeatureKeys.CLOUD_ALLOWANCE, GrantSource.OVERRIDE, null), g(FeatureKeys.OPEN_LOOP, GrantSource.PLAN))
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.OPEN_LOOP, max, usage = Usage(5000, null, dec1)))
    }

    @Test fun aLimitOfZeroIsReachedAtOnceAndSaysWhenItResets() {
        val zero = view(Standing.CURRENT, g(FeatureKeys.CLOUD_ALLOWANCE, GrantSource.PLAN, 0))
        assertEquals(GateDecision.LimitReached(0, 0, dec1), decide(FeatureKeys.CLOUD_ALLOWANCE, zero))
    }

    @Test fun paidPlansUseTheirOwnLargerLimit() {
        val pro = view(Standing.CURRENT, g(FeatureKeys.CLOUD_ALLOWANCE, GrantSource.PLAN, 250), g(FeatureKeys.OPEN_LOOP, GrantSource.PLAN))
        assertEquals(GateDecision.Allowed, decide(FeatureKeys.OPEN_LOOP, pro, usage = Usage(100, 250, dec1)))
        assertEquals(GateDecision.LimitReached(250, 250, dec1), decide(FeatureKeys.OPEN_LOOP, pro, usage = Usage(250, 250, dec1)))
    }
}
