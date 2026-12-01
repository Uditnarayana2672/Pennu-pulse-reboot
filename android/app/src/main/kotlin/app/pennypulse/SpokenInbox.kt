package app.pennypulse

import app.pennypulse.domain.voice.SpokenQuestion
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A spoken question on its way from the Speak shortcut's window to the app, which opens it in a new chat (LLD 22 §13). Held in
 * memory only: if the process dies first, it is gone, like anything else said and not yet sent.
 */
@Singleton
class SpokenInbox @Inject constructor() {
    private val held = MutableStateFlow<SpokenQuestion?>(null)
    val question: StateFlow<SpokenQuestion?> = held.asStateFlow()

    fun put(question: SpokenQuestion) {
        held.value = question
    }

    fun take(): SpokenQuestion? = held.value.also { held.value = null }
}
