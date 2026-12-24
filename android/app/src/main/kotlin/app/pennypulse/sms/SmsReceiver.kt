package app.pennypulse.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony

/** A text arrived. Its words are not touched here; the worker reads the inbox a few seconds later. */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION) SmsWorker.enqueue(context, arrived = true)
    }
}
