package app.pennypulse.domain.voice

import app.pennypulse.domain.gate.GateDecision
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** S8-C3: every combination of gate x install state x Android availability x permission. */
class EngineChooserTest {
    private val gates = listOf(
        GateDecision.Allowed,
        GateDecision.Locked,
        GateDecision.Hidden,
        GateDecision.Unsupported,
        GateDecision.LimitReached(1, 1, LocalDate.of(2026, 12, 1)),
    )

    private fun expected(gate: GateDecision, install: VoiceInstallState, android: SpeechAvailability): SpeechEngine? {
        val androidReady = android == SpeechAvailability.READY || android == SpeechAvailability.NO_PERMISSION
        val whisper = gate == GateDecision.Allowed &&
            install in setOf(VoiceInstallState.READY, VoiceInstallState.MARGINAL, VoiceInstallState.UPDATING)
        return when {
            whisper && !(install == VoiceInstallState.MARGINAL && androidReady) -> SpeechEngine.WHISPER_LOCAL
            androidReady -> SpeechEngine.ANDROID_ON_DEVICE
            else -> null
        }
    }

    private data class Case(val gate: GateDecision, val install: VoiceInstallState, val android: SpeechAvailability, val mic: Boolean)

    private val allCases = gates.flatMap { g ->
        VoiceInstallState.entries.flatMap { i ->
            SpeechAvailability.entries.flatMap { a -> listOf(true, false).map { mic -> Case(g, i, a, mic) } }
        }
    }

    @Test fun everyCombinationFollowsTheOrder() {
        allCases.forEach { c ->
            val want = expected(c.gate, c.install, c.android)
            val shouldBe = when {
                want == null -> EngineChoice.NotAvailable
                c.mic -> EngineChoice.Use(want)
                else -> EngineChoice.AskPermission(want)
            }
            assertEquals(shouldBe, EngineChooser.choose(c.gate, c.install, c.android, c.mic), "$c")
        }
        assertEquals(5 * 9 * 5 * 2, allCases.size)
    }

    @Test fun whisperWinsWhenReadyAndAllowed() {
        assertEquals(
            EngineChoice.Use(SpeechEngine.WHISPER_LOCAL),
            EngineChooser.choose(GateDecision.Allowed, VoiceInstallState.READY, SpeechAvailability.READY, true),
        )
    }

    @Test fun aLockedGateFallsBackToAndroidAndAndroidIsNeverGated() {
        listOf(GateDecision.Locked, GateDecision.Hidden, GateDecision.Unsupported).forEach {
            assertEquals(
                EngineChoice.Use(SpeechEngine.ANDROID_ON_DEVICE),
                EngineChooser.choose(it, VoiceInstallState.READY, SpeechAvailability.READY, true),
            )
        }
    }

    @Test fun aMarginalModelYieldsToAndroidButIsBetterThanNothing() {
        assertEquals(
            EngineChoice.Use(SpeechEngine.ANDROID_ON_DEVICE),
            EngineChooser.choose(GateDecision.Allowed, VoiceInstallState.MARGINAL, SpeechAvailability.READY, true),
        )
        assertEquals(
            EngineChoice.Use(SpeechEngine.WHISPER_LOCAL),
            EngineChooser.choose(GateDecision.Allowed, VoiceInstallState.MARGINAL, SpeechAvailability.NO_ON_DEVICE_RECOGNIZER, true),
        )
    }

    @Test fun neitherEngineMeansNotAvailable() {
        assertEquals(
            EngineChoice.NotAvailable,
            EngineChooser.choose(GateDecision.Allowed, VoiceInstallState.NOT_INSTALLED, SpeechAvailability.NO_ON_DEVICE_RECOGNIZER, true),
        )
    }
}
