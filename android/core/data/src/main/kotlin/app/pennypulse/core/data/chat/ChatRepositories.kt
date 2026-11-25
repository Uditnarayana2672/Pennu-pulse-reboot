package app.pennypulse.core.data.chat

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.withTransaction
import app.pennypulse.core.data.ThemeDataStore
import app.pennypulse.core.data.toDbTime
import app.pennypulse.core.database.chat.ChatConversationEntity
import app.pennypulse.core.database.chat.ChatDatabase
import app.pennypulse.core.database.chat.ChatMessageEntity
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.chat.AnswerSection
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatRules
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.chat.CloudDetail
import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.StepStatus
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
class RoomChatStore @Inject constructor(
    private val db: ChatDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context? = null,
) : ChatStore {
    private val checkpoints get() = appContext?.noBackupFilesDir?.resolve(ChatRules.AGENT_CHECKPOINT_DIRECTORY)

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
        checkpoints?.listFiles()?.filter { it.lastModified() < cutoff.toEpochMilli() }?.forEach { it.delete() }
        dao.deleteMessagesBefore(cutoff.toDbTime()).also { dao.deleteEmptyConversations() }
    }

    override suspend fun deleteAll() {
        db.withTransaction {
            checkpoints?.deleteRecursively()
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

/**
 * `trace_json`: the trace as stored with its message. Internal to the phone, never backed up. P13 part H added each step's status,
 * time, data, cloud detail, reasoning and retry mark; rows written before that decode with the defaults (done, no detail).
 */
internal object TraceJson {
    fun encode(t: Trace): String = JSONObject().apply {
        put("duration_ms", t.durationMs)
        put("sent", t.sent ?: JSONObject.NULL)
        put("kept", JSONArray(t.kept))
        if (t.sections.isNotEmpty()) {
            put(
                "sections",
                JSONArray(
                    t.sections.map {
                        JSONObject().put("title", it.title).put("text", it.text).put("visual", it.visual).put("followups", JSONArray(it.followups))
                    },
                ),
            )
        }
        put("steps", JSONArray(t.steps.map(::step)))
    }.toString()

    private fun step(s: TraceStep): JSONObject = JSONObject().apply {
        put("name", s.name)
        put("place", s.place.name)
        put("tool", s.tool)
        s.goal?.let { put("goal", it) }
        put("result", s.result ?: JSONObject.NULL)
        put("status", s.status.name)
        put("ms", s.ms ?: JSONObject.NULL)
        if (s.data.isNotEmpty()) put("data", rows(s.data))
        s.cloud?.let { c ->
            put(
                "cloud",
                JSONObject().apply {
                    put("sent", c.sent)
                    put("kept", JSONArray(c.kept))
                    put("reply", c.reply ?: JSONObject.NULL)
                    if (c.swaps.isNotEmpty()) put("swaps", rows(c.swaps))
                    put("checked", c.checked ?: JSONObject.NULL)
                    put("invented", JSONArray(c.invented))
                },
            )
        }
        if (s.reasoning.isNotEmpty()) put("reasoning", JSONArray(s.reasoning))
        if (s.notes.isNotEmpty()) put("notes", JSONArray(s.notes))
        if (s.retry) put("retry", true)
    }

    private fun rows(rows: List<DataRow>) = JSONArray(rows.map { JSONObject().put("label", it.label).put("value", it.value) })

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key)

    private fun JSONArray?.strings(): List<String> = this?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()

    private fun JSONArray?.rows(): List<DataRow> =
        this?.let { a -> (0 until a.length()).map { a.getJSONObject(it).let { r -> DataRow(r.optString("label"), r.optString("value")) } } }.orEmpty()

    fun decode(json: String): Trace {
        val o = JSONObject(json)
        val steps = o.optJSONArray("steps")?.let { a ->
            (0 until a.length()).map { i ->
                val s = a.getJSONObject(i)
                TraceStep(
                    name = s.getString("name"),
                    place = StepPlace.entries.firstOrNull { it.name == s.optString("place") } ?: StepPlace.PHONE,
                    tool = s.optString("tool"),
                    result = s.text("result"),
                    // A trace is stored only when its run ended, so a step that never finished did not.
                    status = StepStatus.entries.firstOrNull { it.name == s.optString("status") }?.takeIf { it != StepStatus.RUNNING } ?: StepStatus.DONE,
                    ms = if (s.has("ms") && !s.isNull("ms")) s.getLong("ms") else null,
                    data = s.optJSONArray("data").rows(),
                    cloud = s.optJSONObject("cloud")?.let { c ->
                        CloudDetail(
                            sent = c.optString("sent"),
                            kept = c.optJSONArray("kept").strings(),
                            reply = c.text("reply"),
                            swaps = c.optJSONArray("swaps").rows(),
                            checked = if (c.has("checked") && !c.isNull("checked")) c.getInt("checked") else null,
                            invented = c.optJSONArray("invented").strings(),
                        )
                    },
                    reasoning = s.optJSONArray("reasoning").strings(),
                    goal = s.text("goal"),
                    notes = s.optJSONArray("notes").strings(),
                    retry = s.optBoolean("retry", false),
                )
            }
        }.orEmpty()
        val sections = o.optJSONArray("sections")?.let { a ->
            (0 until a.length()).map { i ->
                val part = a.getJSONObject(i)
                AnswerSection(part.getString("title"), part.getString("text"), part.text("visual"), part.optJSONArray("followups").strings())
            }
        }.orEmpty()
        return Trace(steps, o.optLong("duration_ms"), o.text("sent"), o.optJSONArray("kept").strings(), sections)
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

/** Gate 6 and the question-log switch (P13 part H), in the theme's preferences file: per phone, never in the backup. */
@Singleton
class CloudConsentStore @Inject constructor(@ThemeDataStore private val store: DataStore<Preferences>) : CloudConsent {
    override val noticeSeen: Flow<Boolean> = store.data.map { it[NOTICE] ?: false }.distinctUntilChanged()

    override val questionLog: Flow<Boolean> = store.data.map { it[QLOG] ?: true }.distinctUntilChanged()

    override suspend fun accept(questionLog: Boolean) {
        store.edit {
            it[NOTICE] = true
            it[QLOG] = questionLog
        }
    }

    override suspend fun setQuestionLog(on: Boolean) {
        store.edit { it[QLOG] = on }
    }

    private companion object {
        val NOTICE = booleanPreferencesKey("cloud_notice_seen")
        val QLOG = booleanPreferencesKey("question_log")
    }
}
