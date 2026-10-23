package app.pennypulse.feature.onboarding

import androidx.lifecycle.SavedStateHandle
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.domain.repo.AppLockRepository
import app.pennypulse.feature.onboarding.lock.PinMessage
import app.pennypulse.feature.onboarding.lock.PinStage
import app.pennypulse.feature.onboarding.lock.SetPinViewModel
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

private class FakeLock(var pin: String = "1234") : AppLockRepository {
    val state = MutableStateFlow(AppLockSettings(enabled = true))
    override val settings = state
    override suspend fun current() = state.value
    override suspend fun enable(pin: String) {
        this.pin = pin
        state.value = state.value.copy(enabled = true, failedAttempts = 0)
    }
    override suspend fun disable() = Unit
    override suspend fun verify(pin: String): Boolean = (pin == this.pin).also { ok ->
        state.value = state.value.copy(failedAttempts = if (ok) 0 else state.value.failedAttempts + 1)
    }
    override suspend fun setBiometric(enabled: Boolean) = Unit
    override suspend fun setDelay(delay: AutoLockDelay) = Unit
    override suspend fun setHideInRecents(hide: Boolean) = Unit
}

/** "Change PIN" proves the current PIN first, and only then replaces it. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChangePinTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = Clock.fixed(Instant.parse("2026-10-23T10:00:00Z"), ZoneOffset.UTC)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(repo: FakeLock, change: Boolean) = SetPinViewModel(repo, clock, SavedStateHandle(mapOf(SetPinViewModel.ARG_CHANGE to change)))

    private fun SetPinViewModel.type(pin: String) {
        pin.forEach(::digit)
        submit()
    }

    @Test fun changingAsksForTheCurrentPinThenANewOneTwice() = runTest(dispatcher) {
        val repo = FakeLock()
        val v = vm(repo, change = true)
        assertEquals(PinStage.CURRENT, v.stage.value)
        v.type("1234")
        advanceUntilIdle()
        assertEquals(PinStage.NEW, v.stage.value)
        v.type("5678")
        assertEquals(PinStage.CONFIRM, v.stage.value)
        v.type("5678")
        advanceUntilIdle()
        assertEquals("5678", repo.pin)
    }

    @Test fun aWrongCurrentPinIsRefusedAndCountsAsAFailedAttempt() = runTest(dispatcher) {
        val repo = FakeLock()
        val v = vm(repo, change = true)
        v.type("0000")
        advanceUntilIdle()
        assertEquals(PinStage.CURRENT, v.stage.value)
        assertIs<PinMessage.Wrong>(v.state.value.message)
        assertEquals(1, repo.state.value.failedAttempts)
        assertEquals("1234", repo.pin)
    }

    @Test fun turningTheLockOnSkipsTheCurrentPin() = runTest(dispatcher) {
        val v = vm(FakeLock(), change = false)
        assertEquals(PinStage.NEW, v.stage.value)
    }

    @Test fun aMismatchedConfirmationStartsTheNewPinAgainAndKeepsTheOldOne() = runTest(dispatcher) {
        val repo = FakeLock()
        val v = vm(repo, change = true)
        v.type("1234")
        advanceUntilIdle()
        v.type("5678")
        v.type("8765")
        advanceUntilIdle()
        assertEquals(PinStage.NEW, v.stage.value)
        assertEquals(PinMessage.Mismatch, v.state.value.message)
        assertEquals("1234", repo.pin)
    }
}
