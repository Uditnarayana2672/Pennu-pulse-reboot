package app.pennypulse.core.ai.memory

import app.pennypulse.core.ai.harness.CloudReadiness
import app.pennypulse.core.ai.harness.ContextSnapshot
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.AgentPrivacy
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatSessions
import app.pennypulse.domain.chat.ChatSummary
import app.pennypulse.domain.chat.ReflectionDue
import app.pennypulse.domain.chat.TitleSource
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.memory.MemoryCandidate
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.memory.MemoryRules
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.memory.MemoryValidator
import app.pennypulse.domain.memory.MemoryValue
import app.pennypulse.domain.memory.PLACEHOLDER
import app.pennypulse.domain.memory.SourceMessage
import app.pennypulse.domain.memory.Verdict
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.getOrNull
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Port: the `reflect` call. Null when it couldn't be made now (offline, server paused): the chat is tried again later. */
fun interface ReflectionModel {
    suspend fun reflect(requestId: String, body: JsonObject): String?
}

/**
 * Session-end reflection (LLD 22 §11.3): one background call for each ended chat with something new in it. It never counts as a use.
 * It never runs while the app is locked, signed out or before the cloud notice; what can't run now runs at a later start, and is
 * dropped after seven days. Everything sent is masked; everything saved has passed [MemoryValidator].
 */
class Reflector(
    private val sessions: ChatSessions,
    private val memory: MemoryStore,
    private val context: HarnessContext,
    private val model: ReflectionModel,
    private val lock: AppLockState,
    private val clock: Clock,
    private val ids: IdGenerator,
) {
    private class Request(val body: JsonObject, val privacy: AgentPrivacy, val sources: Map<String, SourceMessage>, val lines: Map<String, String>)

    private val running = Mutex()

    suspend fun run() {
        if (!running.tryLock()) return
        try {
            for (due in sessions.awaitingReflection()) {
                if (lock.isLocked()) return
                if (due.sessionId != sessions.currentId.value && !reflect(due)) return
            }
        } finally {
            running.unlock()
        }
    }

    /** False when nothing more can be done now. */
    private suspend fun reflect(due: ReflectionDue): Boolean {
        val said = sessions.messages(due.sessionId).filter {
            (it.role == ChatRole.USER || it.role == ChatRole.ASSISTANT) &&
                it.text.isNotBlank() &&
                (due.since == null || it.createdAt > due.since)
        }
        if (Duration.between(due.endedAt, clock.instant()) > MemoryRules.REFLECT_WITHIN || !worthIt(said)) return done(due)
        val snapshot = context.snapshot()
        if (snapshot.cloud != CloudReadiness.READY) return false
        val request = request(due, said, snapshot) ?: return done(due)
        val reply = model.reflect(ids.newId(), request.body) ?: return false
        if (lock.isLocked()) return false
        // Deleted while the call was out: nothing is learned from a chat the user removed.
        if (sessions.messages(due.sessionId).isEmpty()) return true
        apply(due, request, reply)
        return true
    }

    private suspend fun done(due: ReflectionDue): Boolean {
        sessions.saveReflection(due.sessionId, null, due.lastMessageAt)
        return true
    }

    /** LLD 22 §11.3: at least two messages from the user, one of them about themself, people, preferences or goals. */
    private fun worthIt(messages: List<ChatMessage>): Boolean {
        val users = messages.filter { it.role == ChatRole.USER }
        return users.size >= MemoryRules.MIN_USER_MESSAGES && users.any { ABOUT_THE_USER.containsMatchIn(it.text) }
    }

    private suspend fun request(due: ReflectionDue, messages: List<ChatMessage>, snapshot: ContextSnapshot): Request? {
        val privacy = PrivacyFloor.agentRequest(snapshot.identity, snapshot.accountNames)
        val labels = snapshot.categories.map { it.name }
        messages.filter { it.role == ChatRole.USER }.forEach { privacy.findPeople(it.text, labels) }
        val known = memory.lines().mapIndexed { i, line -> "k${i + 1}" to line }
        val remembered = known.map { (id, line) -> Triple(id, line, privacy.remember(line.textMasked, line.values)) }
        val before = sessions.summary(due.sessionId)?.let { privacy.remember(it.textMasked, it.values) }

        // Newest first until the call is full, so a long chat loses its oldest messages (P16b Phase 0 Q7).
        var bytes = 0
        var characters = 0
        val kept = mutableListOf<Pair<ChatMessage, String>>()
        for (message in messages.asReversed()) {
            val masked = if (message.role == ChatRole.USER) {
                privacy.maskStatement(
                    Preparer.prepare(PrepareRequest(message.text.take(MAX_MESSAGE), snapshot.language, snapshot.today, snapshot.categories, snapshot.accounts)),
                )
            } else {
                privacy.maskAnswer(message.text.take(MAX_MESSAGE))
            }
            bytes += masked.toByteArray(Charsets.UTF_8).size
            characters += masked.length
            if (kept.isNotEmpty() && (bytes > MAX_BYTES || characters > MAX_CHARACTERS)) break
            kept += message to masked
        }
        kept.reverse()
        val sources = kept.mapIndexed { i, (message, masked) ->
            "m${i + 1}" to SourceMessage(message.id, message.role == ChatRole.USER, message.text, masked, message.createdAt)
        }.toMap()
        val body = buildJsonObject {
            put("language", snapshot.language.stored)
            before?.let { put("summary", it) }
            putJsonArray("memory") {
                remembered.forEach { (id, line, text) ->
                    addJsonObject {
                        put("id", id)
                        put("kind", line.kind.stored)
                        put("text", text)
                    }
                }
            }
            putJsonArray("messages") {
                sources.forEach { (id, source) ->
                    addJsonObject {
                        put("id", id)
                        put("role", if (source.fromUser) "user" else "assistant")
                        put("text", source.masked)
                    }
                }
            }
        }
        val checked = privacy.check(body).getOrNull() ?: return null
        return Request(checked, privacy, sources, known.associate { (id, line) -> id to line.id })
    }

    private suspend fun apply(due: ReflectionDue, request: Request, reply: String) {
        val root = parse(reply) ?: run {
            done(due)
            return
        }
        title(due.sessionId, root.text("title"), request.privacy)
        for (candidate in candidates(root)) learn(candidate, request)
        sessions.saveReflection(due.sessionId, summary(root.text("summary"), request.privacy), due.lastMessageAt)
    }

    /** AL-64: a title the user set stays; the port refuses to replace it. */
    private suspend fun title(sessionId: String, masked: String?, privacy: AgentPrivacy) {
        val filled = privacy.fill(masked?.takeIf { it.isNotBlank() } ?: return)
        if (filled.unknown.isEmpty()) sessions.rename(sessionId, filled.text, TitleSource.AUTO)
    }

    /** Stored masked, with what its placeholders stand for beside it; dropped if it holds one this request never sent. */
    private fun summary(masked: String?, privacy: AgentPrivacy): ChatSummary? {
        val text = masked?.trim()?.take(MAX_SUMMARY)?.takeIf { it.isNotEmpty() } ?: return null
        val values = values(text, privacy) ?: return null
        return ChatSummary(text, values)
    }

    private fun values(text: String, privacy: AgentPrivacy): Map<String, MemoryValue>? {
        val names = PLACEHOLDER.findAll(text).map { it.value.removeSurrounding("{", "}") }.toSet()
        val found = names.mapNotNull { name -> value(name, privacy)?.let { name to it } }.toMap()
        return found.takeIf { it.size == names.size }
    }

    private fun value(name: String, privacy: AgentPrivacy): MemoryValue? = when (val held = privacy.resolve(name)) {
        is Held.Amount -> MemoryValue(minor = held.money.minor)
        is Held.Text -> MemoryValue(text = held.text)
        null -> null
    }

    private suspend fun learn(candidate: MemoryCandidate, request: Request) {
        val existing: List<MemoryLine> = memory.lines()
        val source = request.sources[candidate.messageId]
        val verdict = MemoryValidator.check(candidate, source, { value(it, request.privacy) }, existing, request.lines)
        if (verdict !is Verdict.Accept || source == null) return
        verdict.replaces.forEach { memory.remove(it) }
        memory.save(
            MemoryLine(
                ids.newId(), verdict.kind, verdict.key, verdict.textMasked, verdict.values, verdict.status, source.id,
                verdict.sourceStart, verdict.sourceEnd, source.saidAt,
            ),
        )
    }

    private fun parse(reply: String): JsonObject? = try {
        Json.parseToJsonElement(reply) as? JsonObject
    } catch (_: SerializationException) {
        null
    }

    private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private fun candidates(root: JsonObject): List<MemoryCandidate> = (root["memories"] as? JsonArray).orEmpty().take(MAX_CANDIDATES).mapNotNull(::candidate)

    private fun candidate(element: JsonElement): MemoryCandidate? {
        val item = element as? JsonObject ?: return null
        val evidence = item["evidence"] as? JsonObject ?: return null
        return MemoryCandidate(
            kind = item.text("kind") ?: return null,
            key = item.text("key") ?: return null,
            text = item.text("text") ?: return null,
            messageId = evidence.text("message") ?: return null,
            quote = evidence.text("quote") ?: return null,
            relation = item.text("relation"),
            replaces = item.text("replaces"),
        )
    }

    private companion object {
        /** The relay refuses bodies over 64 KB, and Devanagari takes three bytes a character; about 6,000 tokens of text. */
        const val MAX_BYTES = 40_000
        const val MAX_CHARACTERS = 24_000
        const val MAX_MESSAGE = 4_000
        const val MAX_SUMMARY = 2_400
        const val MAX_CANDIDATES = 12
        val ABOUT_THE_USER = Regex(
            """(?<![\p{L}\p{M}])(i|i'm|i’m|my|me|we|our|mine|mera|meri|mere|mujhe|main|hum|friend|colleague|dost|means|matlab|goal|want|""" +
                """prefer|answers?|short|every|har|chahiye|मेरा|मेरी|मेरे|मुझे|मैं|हम|हमारा|दोस्त|मतलब|चाहिए|हर)(?![\p{L}\p{M}])""",
            RegexOption.IGNORE_CASE,
        )
    }
}
