package app.pennypulse.core.ai.loop

import app.pennypulse.core.ai.context.PlanStep
import app.pennypulse.core.ai.context.TurnPlanUpdate
import app.pennypulse.core.ai.context.TurnToolCall
import app.pennypulse.core.ai.privacy.PrivateBindings
import app.pennypulse.formats.ConfigPayload
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

@Serializable
data class LoopLimits(val turns: Int, val tools: Int, val asks: Int, val revisions: Int, val seconds: Int) {
    companion object {
        fun from(plan: String, config: ConfigPayload? = null): LoopLimits {
            val base = when (plan) {
                "max" -> LoopLimits(7, 10, 2, 2, 40)
                "pro" -> LoopLimits(5, 6, 2, 2, 30)
                else -> LoopLimits(3, 3, 1, 1, 20)
            }
            val tiers = config?.limits?.get("agentLoop") as? JsonObject
            val values = tiers?.get(plan) as? JsonObject
            fun limit(key: String, fallback: Int, min: Int): Int =
                (values?.get(key) as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull?.takeIf { it in min..fallback } ?: fallback
            return LoopLimits(
                limit("turns", base.turns, 1),
                limit("tools", base.tools, 0),
                limit("asks", base.asks, 0),
                limit("revisions", base.revisions, 0),
                limit("seconds", base.seconds, 1),
            )
        }
    }
}

@Serializable
data class LoopGoal(val id: String, val segment: Int, val text: String, val simple: TurnToolCall? = null, val localResult: String? = null)

@Serializable
data class LedgerStep(val id: String, val call: TurnToolCall, val status: String = "pending", val result: String = "", val why: String = "")

@Serializable
data class TaskLedger(
    val goals: MutableList<LoopGoal>,
    val plan: MutableList<LedgerStep>,
    val budget: LoopLimits,
    val open: MutableList<String> = mutableListOf(),
    val covered: MutableSet<String> = mutableSetOf(),
    var turn: Int = 0,
    var calls: Int = 0,
    var asks: Int = 0,
    var revisions: Int = 0,
    var switched: Boolean = false,
    var expanded: String? = null,
    var feedback: String = "",
    var coverageRewrite: Boolean = false,
) {
    fun wire(): JsonObject = WIRE.encodeToJsonElement(this).jsonObject

    private companion object {
        val WIRE = Json { encodeDefaults = true }
    }

    fun append(call: TurnToolCall, why: String = "") = LedgerStep("r${plan.size + 1}", call, why = why).also(plan::add)

    fun revise(update: TurnPlanUpdate, allowed: (PlanStep) -> Boolean): Boolean {
        val touched = update.skip.map { it.id } + update.replace.map { it.id }
        val additions = update.add + update.replace.map { it.step }
        if (revisions >= budget.revisions || additions.size + touched.size == 0 || plan.size + update.add.size > 32) return false
        if (touched.distinct() != touched || touched.any { id -> plan.none { it.id == id && it.status == "pending" } } || !additions.all(allowed)) return false
        update.skip.forEach { skip -> change(skip.id) { it.copy(status = "skipped", result = skip.why) } }
        update.replace.forEach { (id, step) -> change(id) { it.copy(call = TurnToolCall(step.tool, step.args), why = step.why) } }
        update.add.forEach { append(TurnToolCall(it.tool, it.args), it.why) }
        revisions++
        return true
    }

    fun change(id: String, edit: (LedgerStep) -> LedgerStep) {
        val i = plan.indexOfFirst { it.id == id }
        plan[i] = edit(plan[i])
    }
}

@Serializable
internal data class Checkpoint(
    val ledger: TaskLedger,
    val bindings: PrivateBindings,
    val latest: JsonObject?,
    val deadline: Long,
    val waiting: String? = null,
    val finished: String? = null,
    val failures: Int = 0,
    val messageId: String? = null,
    val owner: String? = null,
    val deferred: List<LoopGoal> = emptyList(),
    val offered: Set<String> = emptySet(),
    val playbook: JsonObject? = null,
)

/** One atomic, app-private checkpoint per message. The app supplies a no-backup directory. */
class LedgerStore(private val dir: File, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private fun file(id: String): File {
        require(Regex("[A-Za-z0-9_-]{1,64}").matches(id))
        return File(dir, id)
    }

    internal suspend fun load(id: String): Checkpoint? = withContext(io) { read(file(id)) }

    private fun read(file: File): Checkpoint? = try {
        Json.decodeFromString<Checkpoint>(file.readText())
    } catch (_: java.io.FileNotFoundException) {
        null
    } catch (_: SerializationException) {
        file.delete()
        null
    }

    internal suspend fun find(messageId: String, owner: String?): Checkpoint? = withContext(io) {
        dir.listFiles().orEmpty().filter { it.isFile && !it.name.endsWith(".tmp") }.firstNotNullOfOrNull { candidate ->
            read(candidate)?.takeIf { it.messageId == messageId && it.owner == owner }
        }
    }

    /** Drop checkpoints belonging to conversations already cleared from the local chat store. */
    internal suspend fun forMessage(messageId: String, owner: String?, liveMessages: Set<String>): Pair<String, Checkpoint>? = withContext(io) {
        var found: Pair<String, Checkpoint>? = null
        for (candidate in dir.listFiles().orEmpty().filter { it.isFile && !it.name.endsWith(".tmp") }) {
            val state = read(candidate) ?: continue
            if (state.messageId !in liveMessages || state.owner != owner) {
                candidate.delete()
            } else if (state.messageId == messageId) {
                found = candidate.name to state
            }
        }
        found
    }

    internal suspend fun save(id: String, state: Checkpoint) = withContext(io) {
        dir.mkdirs()
        val target = file(id)
        val tmp = File.createTempFile("ledger-", ".tmp", dir)
        try {
            tmp.outputStream().use {
                it.write(Json.encodeToString(state).toByteArray())
                it.fd.sync()
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }
}
