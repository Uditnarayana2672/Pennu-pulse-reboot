package app.pennypulse.core.ai.memory

import app.pennypulse.core.ai.context.ConversationWindow
import app.pennypulse.core.ai.harness.CloudReadiness
import app.pennypulse.core.ai.harness.ContextSnapshot
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.core.ai.privacy.AgentPrivacy
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatSessions
import app.pennypulse.domain.chat.ChatSummary
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.result.getOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Port: the `summarise` call. Null when it couldn't be made (offline, refused): the phone then writes the summary itself. */
fun interface SummaryModel {
    suspend fun summarise(requestId: String, body: JsonObject): String?
}

/**
 * Folds a long chat's oldest messages into its summary (LLD 22 §9.5, S10b-C4), in the background after an answer. It never counts
 * as a use, never runs while the app is locked, and sends nothing signed out or before the cloud notice. When the call fails, or
 * its reply can't be used, code builds the summary from the same masked messages (AL-63).
 */
class Summariser(
    private val sessions: ChatSessions,
    private val context: HarnessContext,
    private val model: SummaryModel,
    private val lock: AppLockState,
    private val ids: IdGenerator,
) {
    /** What one fold sends: the [folded] messages that fit, masked, and the summary so far. [body] is null if the lint refused it. */
    private class Request(val privacy: AgentPrivacy, val previous: String?, val folded: List<Pair<ChatMessage, String>>, val body: JsonObject?)

    private val running = Mutex()

    /** A chat that was never folded may need several folds; the rest wait for the next answer. */
    suspend fun run(sessionId: String) {
        if (!running.tryLock()) return
        try {
            var folds = 0
            while (folds < MAX_FOLDS && foldOnce(sessionId)) folds++
        } finally {
            running.unlock()
        }
    }

    private suspend fun foldOnce(sessionId: String): Boolean {
        if (lock.isLocked()) return false
        val messages = sessions.messages(sessionId)
        val before = sessions.summary(sessionId)
        val due = ConversationWindow.due(messages, before)
        if (due.isEmpty()) return false
        val snapshot = context.snapshot()
        if (snapshot.cloud != CloudReadiness.READY) return false
        val request = request(messages, due, before, snapshot)
        val reply = request.body?.let { model.summarise(ids.newId(), it) }
        if (lock.isLocked()) return false
        val written = reply?.let { written(it, request.privacy) }
        val summary = written ?: fallback(request) ?: return false
        AgentMetrics.record(if (written != null) "summary.model" else "summary.code")
        // Refused when the chat was deleted, or got another summary (reflection), while the call was out.
        return sessions.saveFold(sessionId, summary.copy(uptoMessageId = request.folded.last().first.id), before?.uptoMessageId)
    }

    private fun request(messages: List<ChatMessage>, due: List<ChatMessage>, before: ChatSummary?, snapshot: ContextSnapshot): Request {
        val privacy = PrivacyFloor.agentRequest(snapshot.identity, snapshot.accountNames)
        val labels = snapshot.categories.map { it.name }
        // Names said anywhere in the chat are masked, not only those in the messages being folded.
        messages.filter { it.role == ChatRole.USER }.forEach { privacy.findPeople(it.text, labels) }
        val previous = before?.let { privacy.remember(it.textMasked, it.values) }
        var bytes = previous?.toByteArray(Charsets.UTF_8)?.size ?: 0
        val fits = mutableListOf<Pair<ChatMessage, String>>()
        // Oldest first: what doesn't fit stays out of the summary and is folded next time, so nothing is skipped.
        for (message in due) {
            val masked = privacy.maskMessage(message, snapshot)
            bytes += masked.toByteArray(Charsets.UTF_8).size
            if (fits.isNotEmpty() && bytes > MAX_CALL_BYTES) break
            fits += message to masked
        }
        // "chai 21" and Penny's "Logged ₹21": hidden in one, it is hidden in both, or the lint would refuse the whole call.
        val hidden = fits.map { (message, masked) -> message to privacy.hideRepeats(masked) }
        val summarySoFar = previous?.let(privacy::hideRepeats)
        val body = buildJsonObject {
            put("language", snapshot.language.stored)
            summarySoFar?.let { put("summary", it) }
            putJsonArray("messages") {
                hidden.forEach { (message, masked) ->
                    addJsonObject {
                        put("role", message.role.name.lowercase())
                        put("text", masked)
                    }
                }
            }
        }
        return Request(privacy, summarySoFar, hidden, privacy.check(body).getOrNull())
    }

    /** The model's summary, if it is one: the asked headings, and no placeholder this request didn't send. */
    private fun written(reply: String, privacy: AgentPrivacy): ChatSummary? {
        val root = try {
            Json.parseToJsonElement(reply) as? JsonObject
        } catch (_: SerializationException) {
            null
        }
        val text = (root?.get("summary") as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim().orEmpty()
        if (SummaryText.sections(text, strict = true).isEmpty()) return null
        return privacy.summaryOf(SummaryText.within(text, MAX_SUMMARY))
    }

    private fun fallback(request: Request): ChatSummary? = request.privacy.summaryOf(
        SummaryText.fromCode(
            request.previous,
            asked = request.folded.filter { it.first.role == ChatRole.USER }.map { it.second },
            lastAnswer = request.folded.lastOrNull { it.first.role == ChatRole.ASSISTANT }?.second,
        ),
    )

    private companion object {
        const val MAX_FOLDS = 5
    }
}
