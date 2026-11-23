package app.pennypulse.feature.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.VoiceInstallState
import app.pennypulse.domain.voice.VoiceModelOffer
import app.pennypulse.domain.voice.VoiceModelView
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Voice model screen (P14 E1): every state, and the two main states in all five themes. The sizes and RAM figures are invented test
 * values (the real ones come from the manifest and the device check). The comp has no PNG for this screen; the layout follows `s-slm`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class VoiceModelScreenTest {
    @get:Rule val rule = createComposeRule()

    private val base = VoiceModelView(
        offer = VoiceModelOffer.DOWNLOAD,
        install = VoiceInstallState.NOT_INSTALLED,
        sizeBytes = 104_000_000,
        needsRamMb = 2_500,
        needsSdk = 26,
        phoneRamMb = 6_000,
        fitsPhone = true,
    )

    private fun shoot(name: String, view: VoiceModelView = base, actions: VoiceModelActions = VoiceModelActions()) {
        rule.setContent { PhoneFrame { VoiceModelScreen(view, actions) } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    private val installed = base.copy(install = VoiceInstallState.READY, version = "1", engine = SpeechEngine.WHISPER_LOCAL)

    @Test fun download() = shoot("voice-model-download")

    @Test fun downloading() = shoot(
        "voice-model-downloading",
        base.copy(install = VoiceInstallState.DOWNLOADING, doneBytes = 41_000_000, totalBytes = 104_000_000),
    )

    @Test fun paused() = shoot("voice-model-paused", base.copy(install = VoiceInstallState.PAUSED, doneBytes = 41_000_000, totalBytes = 104_000_000))

    @Test fun checking() = shoot("voice-model-checking", base.copy(install = VoiceInstallState.SELF_TEST, doneBytes = 104_000_000, totalBytes = 104_000_000))

    @Test fun installed() = shoot("voice-model-installed", installed)

    @Test fun slowPhone() = shoot("voice-model-marginal", installed.copy(install = VoiceInstallState.MARGINAL))

    @Test fun failed() = shoot("voice-model-failed", base.copy(install = VoiceInstallState.FAILED))

    @Test fun notEnoughSpace() = shoot("voice-model-no-space", base.copy(offer = VoiceModelOffer.NEEDS_SPACE, spaceShortBytes = 300_000_000))

    @Test fun lockedOffersThePackAndRestore() = shoot("voice-model-locked", base.copy(offer = VoiceModelOffer.PURCHASE_PACK))

    @Test fun unsupportedPhone() =
        shoot("voice-model-unsupported", base.copy(offer = VoiceModelOffer.UNSUPPORTED, fitsPhone = false, phoneRamMb = 1_800))

    @Test fun androidVoiceIsInUseWhenNoModel() = shoot("voice-model-android", base.copy(engine = SpeechEngine.ANDROID_ON_DEVICE))

    @Test fun downloadDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("voice-model-download-daylight") }

    @Test fun downloadParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("voice-model-download-parchment") }

    @Test fun downloadRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("voice-model-download-royal") }

    @Test fun downloadLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("voice-model-download-lilac") }

    @Test fun installedDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot("voice-model-installed-daylight", installed) }

    @Test fun installedParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot("voice-model-installed-parchment", installed) }

    @Test fun installedRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot("voice-model-installed-royal", installed) }

    @Test fun installedLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot("voice-model-installed-lilac", installed) }

    @Test fun theButtonsCallTheirActions() {
        val calls = mutableListOf<String>()
        val actions = VoiceModelActions(onDownload = { calls += "download" }, onPlans = { calls += "plans" }, onRestore = { calls += "restore" })
        rule.setContent { PhoneFrame { VoiceModelScreen(base, actions) } }
        rule.onNodeWithText("Download · 104 MB · Wi-Fi only").performClick()
        assertEquals(listOf("download"), calls)
    }

    @Test fun lockedButtonsCallPlansAndRestore() {
        val calls = mutableListOf<String>()
        val actions = VoiceModelActions(onPlans = { calls += "plans" }, onRestore = { calls += "restore" })
        rule.setContent { PhoneFrame { VoiceModelScreen(base.copy(offer = VoiceModelOffer.PURCHASE_PACK), actions) } }
        rule.onNodeWithText("Get it with the pack").performClick()
        rule.onNodeWithText("Restore purchase").performClick()
        assertEquals(listOf("plans", "restore"), calls)
    }

    @Test fun removeAsksFirst() {
        val calls = mutableListOf<String>()
        rule.setContent { PhoneFrame { VoiceModelScreen(installed, VoiceModelActions(onRemove = { calls += "remove" })) } }
        rule.onNodeWithText("Remove from this phone").performClick()
        assertEquals(emptyList<String>(), calls)
        rule.onNodeWithText("Remove").performClick()
        assertEquals(listOf("remove"), calls)
    }
}
