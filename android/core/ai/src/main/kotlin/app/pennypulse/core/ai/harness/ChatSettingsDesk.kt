package app.pennypulse.core.ai.harness

import app.pennypulse.core.actions.settings.ChatSettings
import app.pennypulse.domain.result.PennyResult

/** [SettingsDesk] over [ChatSettings]. */
class ChatSettingsDesk(private val settings: ChatSettings) : SettingsDesk {
    override suspend fun apply(
        key: String,
        value: String,
    ): PennyResult<String> =
        when (val r = settings.applyWithUndo(key, value)) {
            is PennyResult.Ok -> PennyResult.Ok(r.value.undoId)
            is PennyResult.Err -> r
        }

    override suspend fun undo(undoId: String): PennyResult<Unit> = settings.undo(undoId)

    override suspend fun canWrite(
        key: String,
        value: String,
    ): Boolean = settings.write(key, value) != null
}
