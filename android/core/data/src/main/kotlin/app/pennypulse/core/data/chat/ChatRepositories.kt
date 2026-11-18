package app.pennypulse.core.data.chat

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.withTransaction
import app.pennypulse.core.data.ThemeDataStore
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.chat.ChatConversationEntity
import app.pennypulse.core.database.chat.ChatDatabase
import app.pennypulse.core.database.chat.ChatMessageEntity
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatRules
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

/** The chat history in `chat.db` (LLD 11 §2). */
@OptIn(ExperimentalCoroutinesApi::class)
class RoomChatStore @Inject constructor(private val db: ChatDatabase, private val clock: Clock, private val ids: IdGenerator) : ChatStore {
    private val dao get() = db.chatDao()

    override fun observeCurrent(): Flow<List<ChatMessage>> =
        dao.observeLatest().map { it?.id }.distinctUntilChanged().flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else dao.observeMessages(id).map { rows -> rows.map(::toDomain) }
        }

    override suspend fun append(role: ChatRole, text: String, trace: Trace?, visuals: List<String>, proposalBatchId: String?): ChatMessage =
        db.withTransaction {
            val now = Instant.now(clock)
            val stamp = now.toDbTime()
            val latest = dao.latest()
            val conversation = if (latest == null || Instant.parse(latest.lastMessageAt).isBefore(now.minus(ChatRules.NEW_CONVERSATION_AFTER))) {
                ChatConversationEntity(ids.newId(), stamp, stamp).also { dao.insertConversation(it) }
            } else {
                latest.also { dao.touch(it.id, stamp) }
            }
            val row = ChatMessageEntity(
                id = ids.newId(), conversationId = conversation.id, role = role.name, text = text, textMasked = null,
                traceJson = trace?.let(TraceJson::encode), visualsJson = visuals.takeIf { it.isNotEmpty() }?.let { JSONArray(it).toString() },
                proposalBatchId = proposalBatchId, createdAt = stamp,
            )
            dao.insertMessage(row)
            toDomain(row)
        }

    override suspend fun startNew() {
        val stamp = Instant.now(clock).toDbTime()
        dao.insertConversation(ChatConversationEntity(ids.newId(), stamp, stamp))
    }

    override suspend fun deleteBefore(cutoff: Instant): Int = db.withTransaction {
        dao.deleteMessagesBefore(cutoff.toDbTime()).also { dao.deleteEmptyConversations() }
    }

    override suspend fun deleteAll() {
        db.withTransaction {
            dao.deleteAllMessages()
            dao.deleteAllConversations()
        }
    }

    private fun toDomain(row: ChatMessageEntity) = ChatMessage(
        id = row.id,
        conversationId = row.conversationId,
        role = ChatRole.entries.firstOrNull { it.name == row.role } ?: ChatRole.NOTE,
        text = row.text,
        createdAt = Instant.parse(row.createdAt),
        trace = row.traceJson?.let(TraceJson::decode),
        visuals = row.visualsJson?.let { json -> JSONArray(json).let { a -> (0 until a.length()).map { a.getString(it) } } }.orEmpty(),
        proposalBatchId = row.proposalBatchId,
    )
}

/** `trace_json`: the trace as stored with its message. Internal to the phone, never backed up. */
internal object TraceJson {
    fun encode(t: Trace): String = JSONObject().apply {
        put("duration_ms", t.durationMs)
        put("sent", t.sent ?: JSONObject.NULL)
        put("kept", JSONArray(t.kept))
        put(
            "steps",
            JSONArray(
                t.steps.map { s ->
                    JSONObject().put("name", s.name).put("place", s.place.name).put("tool", s.tool).put("result", s.result ?: JSONObject.NULL)
                },
            ),
        )
    }.toString()

    fun decode(json: String): Trace {
        val o = JSONObject(json)
        val steps = o.optJSONArray("steps")?.let { a ->
            (0 until a.length()).map { i ->
                val s = a.getJSONObject(i)
                TraceStep(
                    s.getString("name"),
                    StepPlace.entries.firstOrNull { it.name == s.optString("place") } ?: StepPlace.PHONE,
                    s.optString("tool"),
                    if (s.isNull("result")) null else s.optString("result"),
                )
            }
        }.orEmpty()
        val kept = o.optJSONArray("kept")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        return Trace(steps, o.optLong("duration_ms"), if (o.isNull("sent")) null else o.optString("sent"), kept)
    }
}

/** Settings → Penny AI → Chat background, in the theme's preferences file like the After you log rows. Default: see-through. */
@Singleton
class ChatLookStore @Inject constructor(@ThemeDataStore private val store: DataStore<Preferences>) : ChatPreferences {
    override val background: Flow<ChatBackground> =
        store.data.map { p -> ChatBackground.entries.firstOrNull { it.name == p[KEY] } ?: ChatBackground.TRANSLUCENT }.distinctUntilChanged()

    override suspend fun set(background: ChatBackground) {
        store.edit { it[KEY] = background.name }
    }

    private companion object {
        val KEY = stringPreferencesKey("chat_background")
    }
}
