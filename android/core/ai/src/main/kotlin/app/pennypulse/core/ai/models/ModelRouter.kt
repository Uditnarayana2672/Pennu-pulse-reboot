package app.pennypulse.core.ai.models

import java.time.Clock

enum class ModelTask(val key: String, val defaults: List<String>) {
    UNDERSTAND("understand", listOf("local.understand", "cloud.small")),
    ASK_REPLY("ask_reply", listOf("code", "local.understand", "cloud.small")),
    LOOP("loop_turn", listOf("cloud.small")),
    EXPLAIN("explain", listOf("cloud.small")),

    /** The Penny voice: one call writes the answer inside a code-chosen shape (LLD 24 §21), replacing `explain` on this app version. */
    COMPOSE("compose", listOf("cloud.small")),

    /** The words of an affordability ask (LLD 24 §7.4): cloud.small, refs only, never counted on its own. */
    AFFORD_ASK("afford_ask", listOf("cloud.small")),

    /** Reflection at the end of a chat (LLD 22 §11.3): never counted as a use. */
    BACKGROUND("reflect", listOf("cloud.small")),
}

data class DeviceState(val online: Boolean = true, val locked: Boolean = false, val hot: Boolean = false, val saver: Boolean = false)

/** Policy can reorder or disable capable workers. Live filters are evaluated before each dispatch. */
class ModelRouter(
    private val policy: () -> Map<String, List<String>> = { emptyMap() },
    private val device: () -> DeviceState = { DeviceState() },
    private val clock: Clock = Clock.systemUTC(),
) {
    @Volatile private var busyUntil = Long.MIN_VALUE

    fun busy() {
        busyUntil = clock.millis() + 300_000
    }

    fun chain(task: ModelTask, ready: Boolean, warm: Boolean, cloudAllowed: Boolean): List<String> {
        val state = device()
        return (policy()[task.key] ?: task.defaults).distinct().filter { worker ->
            worker in task.defaults &&
                when (worker) {
                    "code" -> true
                    "local.understand" -> ready && (warm || !(state.hot || state.saver))
                    "cloud.small" -> !state.locked && state.online && cloudAllowed && clock.millis() >= busyUntil
                    else -> false
                }
        }
    }
}
