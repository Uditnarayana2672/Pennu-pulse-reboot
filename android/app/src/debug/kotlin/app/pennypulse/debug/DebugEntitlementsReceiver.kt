package app.pennypulse.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** adb shell am broadcast -a app.pennypulse.debug.ENTITLEMENT -p app.pennypulse --es plan real|free|pack|pro|max [--ei used N] [--ez no_model true|false] */
@AndroidEntryPoint
class DebugEntitlementsReceiver : BroadcastReceiver() {
    @Inject lateinit var debug: DebugEntitlements

    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra("plan")?.let { name -> DebugPlan.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }?.let { debug.plan = it } }
        if (intent.hasExtra("used")) debug.used = intent.getIntExtra("used", 0)
        if (intent.hasExtra("no_model")) debug.cannotRunModel = intent.getBooleanExtra("no_model", false)
    }
}
