package app.pennypulse.feature.onboarding.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.pennypulse.domain.lock.AppLockSettings
import app.pennypulse.domain.lock.AutoLockDelay
import app.pennypulse.domain.lock.PinAttemptPolicy
import app.pennypulse.domain.lock.PinHasher
import app.pennypulse.domain.repo.AppLockRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PinMessage {
    data object None : PinMessage

    /** A wrong PIN; [triesLeft] free tries remain before a pause. */
    data class Wrong(val triesLeft: Int) : PinMessage

    data class Paused(val seconds: Int) : PinMessage

    data object Mismatch : PinMessage
}

data class PinEntryState(val digits: String = "", val message: PinMessage = PinMessage.None) {
    val canSubmit: Boolean get() = digits.length >= PinHasher.MIN_LENGTH
}

private fun String.appendDigit(d: Char) = if (length < PinHasher.MAX_LENGTH && d in '0'..'9') this + d else this

@HiltViewModel
class LockViewModel @Inject constructor(private val repo: AppLockRepository, private val clock: Clock) : ViewModel() {
    private val _state = MutableStateFlow(PinEntryState())
    val state: StateFlow<PinEntryState> = _state.asStateFlow()
    val settings: StateFlow<AppLockSettings> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppLockSettings())
    private val unlocked = Channel<Unit>(Channel.BUFFERED)
    val unlockedEvents = unlocked.receiveAsFlow()

    fun now(): Instant = Instant.now(clock)

    fun pausedSeconds(): Int = PinAttemptPolicy.remaining(settings.value, now()).let { if (it.isZero) 0 else it.seconds.toInt() + 1 }

    fun digit(d: Char) = _state.update {
        if (pausedSeconds() >
            0
        ) {
            it
        } else {
            it.copy(digits = it.digits.appendDigit(d), message = if (it.message is PinMessage.Wrong) PinMessage.None else it.message)
        }
    }

    fun delete() = _state.update { it.copy(digits = it.digits.dropLast(1)) }

    fun submit() {
        val pin = _state.value.digits
        if (pin.length < PinHasher.MIN_LENGTH) return
        if (pausedSeconds() > 0) {
            _state.update { it.copy(digits = "", message = PinMessage.Paused(pausedSeconds())) }
            return
        }
        viewModelScope.launch {
            if (repo.verify(pin)) {
                _state.value = PinEntryState()
                unlocked.send(Unit)
            } else {
                val s = repo.current()
                val paused = PinAttemptPolicy.remaining(s, now())
                _state.value = PinEntryState(
                    message = if (!paused.isZero) {
                        PinMessage.Paused(paused.seconds.toInt() + 1)
                    } else {
                        PinMessage.Wrong(
                            PinAttemptPolicy.FREE_ATTEMPTS - s.failedAttempts,
                        )
                    },
                )
            }
        }
    }

    /** Biometric success unlocks without touching the failure counter. */
    fun biometricSucceeded() {
        unlocked.trySend(Unit)
    }

    fun tick() = _state.update {
        if (it.message is PinMessage.Paused) {
            it.copy(
                message = pausedSeconds().let { s ->
                    if (s >
                        0
                    ) {
                        PinMessage.Paused(s)
                    } else {
                        PinMessage.None
                    }
                },
            )
        } else {
            it
        }
    }
}

@HiltViewModel
class SetPinViewModel @Inject constructor(private val repo: AppLockRepository) : ViewModel() {
    private val _state = MutableStateFlow(PinEntryState())
    val state: StateFlow<PinEntryState> = _state.asStateFlow()
    private val _confirming = MutableStateFlow(false)
    val confirming: StateFlow<Boolean> = _confirming.asStateFlow()
    private var first: String? = null
    private val done = Channel<Unit>(Channel.BUFFERED)
    val doneEvents = done.receiveAsFlow()

    fun digit(d: Char) = _state.update { it.copy(digits = it.digits.appendDigit(d), message = PinMessage.None) }

    fun delete() = _state.update { it.copy(digits = it.digits.dropLast(1)) }

    fun submit() {
        val pin = _state.value.digits
        if (!PinHasher.isValidPin(pin)) return
        val firstPin = first
        if (firstPin == null) {
            first = pin
            _confirming.value = true
            _state.value = PinEntryState()
        } else if (firstPin == pin) {
            viewModelScope.launch {
                repo.enable(pin)
                done.send(Unit)
            }
        } else {
            first = null
            _confirming.value = false
            _state.value = PinEntryState(message = PinMessage.Mismatch)
        }
    }
}

@HiltViewModel
class AppLockSettingsViewModel @Inject constructor(private val repo: AppLockRepository) : ViewModel() {
    val settings: StateFlow<AppLockSettings> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppLockSettings())

    fun disable() = viewModelScope.launch { repo.disable() }

    fun setBiometric(on: Boolean) = viewModelScope.launch { repo.setBiometric(on) }

    fun setDelay(d: AutoLockDelay) = viewModelScope.launch { repo.setDelay(d) }

    fun setHideInRecents(on: Boolean) = viewModelScope.launch { repo.setHideInRecents(on) }
}
