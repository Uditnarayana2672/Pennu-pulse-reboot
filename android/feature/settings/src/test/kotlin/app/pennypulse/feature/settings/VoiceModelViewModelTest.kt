package app.pennypulse.feature.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.SignInResult
import app.pennypulse.domain.voice.VoiceInstallState
import app.pennypulse.domain.voice.VoiceModelController
import app.pennypulse.domain.voice.VoiceModelOffer
import app.pennypulse.domain.voice.VoiceModelView
import app.pennypulse.domain.voice.VoiceRestoreResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class VoiceModelViewModelTest {
    private class Controller(var restores: ArrayDeque<VoiceRestoreResult>) : VoiceModelController {
        val state = MutableStateFlow(VoiceModelView(VoiceModelOffer.DOWNLOAD, VoiceInstallState.NOT_INSTALLED))
        override val view = state
        val calls = mutableListOf<String>()

        override fun download() {
            calls += "download"
        }

        override fun pause() {
            calls += "pause"
        }

        override suspend fun cancel() {
            calls += "cancel"
        }

        override suspend fun remove() {
            calls += "remove"
        }

        override suspend fun restore(): VoiceRestoreResult {
            calls += "restore"
            return restores.removeFirst()
        }
    }

    private class Auth(private val result: SignInResult) : AuthSession {
        var signIns = 0
        override val state: StateFlow<AuthState> = MutableStateFlow(AuthState.SignedOut)

        override suspend fun signIn(activityContext: Context): SignInResult {
            signIns++
            return result
        }

        override suspend fun signOut() = Unit

        override suspend fun accessToken(forceRefresh: Boolean): String? = null
    }

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun resetMain() = Dispatchers.resetMain()

    private val signedIn = AuthState.SignedIn("sid-a", null)

    @Test fun theButtonsReachTheController() {
        val controller = Controller(ArrayDeque())
        val vm = VoiceModelViewModel(controller, Auth(SignInResult.Cancelled))
        vm.download()
        vm.pause()
        vm.cancel()
        vm.remove()
        assertEquals(listOf("download", "pause", "cancel", "remove"), controller.calls)
    }

    @Test fun restoreWhenSignedInSaysSo() = runBlocking {
        val auth = Auth(SignInResult.Done(signedIn))
        val vm = VoiceModelViewModel(Controller(ArrayDeque(listOf(VoiceRestoreResult.RESTORED))), auth)
        vm.restore(context)
        assertEquals(R.string.voice_restored, vm.messages.first().res)
        assertEquals(0, auth.signIns)
    }

    @Test fun restoreAsksForSignInFirstThenRestores() = runBlocking {
        val controller = Controller(ArrayDeque(listOf(VoiceRestoreResult.NEEDS_SIGN_IN, VoiceRestoreResult.RESTORED)))
        val auth = Auth(SignInResult.Done(signedIn))
        val vm = VoiceModelViewModel(controller, auth)
        vm.restore(context)
        assertEquals(1, auth.signIns)
        assertEquals(listOf("restore", "restore"), controller.calls)
        assertEquals(R.string.voice_restored, vm.messages.first().res)
    }

    @Test fun aClosedSignInSheetRestoresNothingAndSaysNothing() = runBlocking {
        val controller = Controller(ArrayDeque(listOf(VoiceRestoreResult.NEEDS_SIGN_IN)))
        val vm = VoiceModelViewModel(controller, Auth(SignInResult.Cancelled))
        vm.restore(context)
        assertEquals(listOf("restore"), controller.calls)
        assertEquals(null, vm.messages.first().text)
    }

    @Test fun anotherAccountHasNothingToRestore() = runBlocking {
        val vm = VoiceModelViewModel(Controller(ArrayDeque(listOf(VoiceRestoreResult.NOTHING_TO_RESTORE))), Auth(SignInResult.Cancelled))
        vm.restore(context)
        assertEquals(R.string.voice_nothing_to_restore, vm.messages.first().res)
    }

    @Test fun theScreenSeesTheControllersView() = runBlocking<Unit> {
        val controller = Controller(ArrayDeque())
        val vm = VoiceModelViewModel(controller, Auth(SignInResult.Cancelled))
        val job = launch(Dispatchers.Unconfined) { vm.view.collect { } }
        controller.state.value = controller.state.value.copy(install = VoiceInstallState.READY, version = "1")
        assertTrue(vm.view.value?.install == VoiceInstallState.READY)
        job.cancel()
    }
}
