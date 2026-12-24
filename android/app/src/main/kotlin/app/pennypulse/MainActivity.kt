package app.pennypulse

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.pennypulse.core.ui.theme.PennyPalettes
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.sms.SmsWorker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** A FragmentActivity so the biometric prompt can attach to it; still a ComponentActivity underneath. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyTheme(appViewModel.theme.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) { appViewModel.theme.collect(::applyTheme) }
        }
        // S-SE-9: "hide content in recents" is FLAG_SECURE while the lock is on: blank app-switcher preview, no screenshots.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                appViewModel.lockSettings.map { it.enabled && it.hideInRecents }.collect { secure ->
                    if (secure) {
                        window.addFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
            }
        }
        handleOpen(intent)
        setContent { PennyPulseRoot(appViewModel) }
    }

    /** Picks up bank messages the receiver missed, for instance while the phone was saving battery. */
    override fun onStart() {
        super.onStart()
        SmsWorker.enqueue(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOpen(intent)
    }

    /** The reminder notification opens the + page, a shortcut opens Ask Penny (both behind the lock screen when the lock is on). */
    private fun handleOpen(intent: Intent?) {
        when (intent?.getStringExtra(EXTRA_OPEN)) {
            OPEN_ADD -> appViewModel.requestOpen(Routes.ADD)
            OPEN_CHAT -> appViewModel.requestOpen(Routes.ASK_PENNY)
            OPEN_VOICE_MODEL -> appViewModel.requestOpen(Routes.VOICE_MODEL)
            else -> return
        }
        intent?.removeExtra(EXTRA_OPEN)
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_ADD = "add"

        /** The Ask Penny app shortcut (step 9). */
        const val OPEN_CHAT = "chat"
        const val OPEN_VOICE_MODEL = "voice_model"

        /** The app comes forward for a spoken question waiting in [SpokenInbox]; there is nothing else to open. */
        const val OPEN_SPOKEN = "spoken"
    }

    /** The window and system bars follow the chosen theme: dark icons on the light themes, light icons on the dark ones. */
    private fun applyTheme(id: ThemeId) {
        val colors = PennyPalettes.of(id)
        window.setBackgroundDrawable(ColorDrawable(colors.bg.toArgb()))
        val bar = if (colors.isDark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
    }
}
