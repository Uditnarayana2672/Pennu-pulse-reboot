package app.pennypulse.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.core.auth.signInMessage
import app.pennypulse.domain.voice.VoiceModelController
import app.pennypulse.domain.voice.VoiceModelView
import app.pennypulse.domain.voice.VoiceRestoreResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A line for the toast after "Restore purchase": a string resource, or text from the sign-in error. */
data class VoiceModelMessage(val res: Int? = null, val text: String? = null)

/**
 * The Voice model screen and the Settings row (P14 E1). Everything shown comes from [VoiceModelController]; "Restore purchase" uses the
 * existing restore and, when nobody is signed in, asks for sign-in first (S8-C5), the way buying does.
 */
@HiltViewModel
class VoiceModelViewModel @Inject constructor(private val controller: VoiceModelController, private val auth: AuthSession) : ViewModel() {
    val view: StateFlow<VoiceModelView?> = controller.view.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val messageChannel = Channel<VoiceModelMessage>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    fun download() = controller.download()

    fun pause() = controller.pause()

    fun cancel() {
        viewModelScope.launch { controller.cancel() }
    }

    fun remove() {
        viewModelScope.launch { controller.remove() }
    }

    fun restore(activity: Context) {
        viewModelScope.launch {
            var result = controller.restore()
            if (result == VoiceRestoreResult.NEEDS_SIGN_IN) {
                when (val signIn = auth.signIn(activity)) {
                    is SignInResult.Done -> result = controller.restore()
                    else -> return@launch messageChannel.send(VoiceModelMessage(text = signInMessage(activity, signIn)))
                }
            }
            messageChannel.send(
                VoiceModelMessage(
                    res = when (result) {
                        VoiceRestoreResult.RESTORED -> R.string.voice_restored
                        VoiceRestoreResult.NOTHING_TO_RESTORE -> R.string.voice_nothing_to_restore
                        VoiceRestoreResult.NEEDS_SIGN_IN, VoiceRestoreResult.NOT_NOW -> R.string.voice_restore_failed
                    },
                ),
            )
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
