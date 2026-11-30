package app.pennypulse.core.data.chat

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.withTransaction
import app.pennypulse.core.data.ThemeDataStore
import app.pennypulse.core.data.memory.MemoryValuesJson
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
import app.pennypulse.domain.chat.ChatSession
import app.pennypulse.domain.chat.ChatSessions
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.chat.ChatSummary
import app.pennypulse.domain.chat.ChatTitles
import app.pennypulse.domain.chat.CloudDetail
import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.chat.ReflectionDue
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.StepStatus
import app.pennypulse.domain.chat.TitleSource
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * The chats in `chat.db` (LLD 11 §2, LLD 22 §10). One instance for the app: it holds which chat is current, in memory only, so a new
 * process starts with none and nothing is written until the first message.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class RoomChatStore @Inject constructor(
    private val db: ChatDatabase,
    private val clock: Clock,
    private val ids: IdGenerator,
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context? = null,
) : ChatStore,
    ChatSessions {
    private val checkpoints get() = appContext?.noBackupFilesDir?.resolve(ChatRules.AGENT_CHECKPOINT_DIRECTORY)

    private val dao get() = db.chatDao()

    /** Changes to which chat is current happen one at a time, so two first messages can't start two chats. */
    private val switching = Mutex()
    private val current = MutableStateFlow<String?>(null)

    override val currentId: StateFlow<String?> = current.asStateFlow()

    override fun observeCurrent(): Flow<List<ChatMessage>> =
        current.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else dao.observeMessages(id).map { rows -> rows.map(::toDomain) } }

    override suspend fun append(role: ChatRole, text: String, trace: Trace?, visuals: List<String>, proposalBatchId: String?): ChatMessage =
        switching.withLock {
            val (conversationId, message) = db.withTransaction {
                val now = Instant.now(clock)
                val stamp = now.toDbTime()
                val id = current.value?.let { dao.conversation(it)?.id }?.also { dao.touch(it, stamp) } ?: ids.newId().also {
                    val title = text.takeIf { role == ChatRole.USER }?.let { words -> ChatTitles.code(words, now.atZone(clock.zone).toLocalDate()) }
                    dao.insertConversation(ChatConversationEntity(it, stamp, stamp, title = title, messageCount = 1))
                }
                val row = ChatMessageEntity(
                    id = ids.newId(), conversationId = id, role = role.name, text = text, textMasked = null,
                    traceJson = trace?.let(TraceJson::encode), visualsJson = visuals.takeIf { it.isNotEmpty() }?.let { JSONArray(it).toString() },
                    proposalBatchId = proposalBatchId, createdAt = stamp,
                )
                dao.insertMessage(row)
                id to toDomain(row)
            }
            current.value = conversationId
            message
        }

    override suspend fun startNew() = switching.withLock {
        current.value?.let { dao.setEnded(it, Instant.now(clock).toDbTime()) }
        current.value = null
    }

    override fun observeSessions(): Flow<List<ChatSession>> =
        dao.observeSessions().map { rows -> rows.map { toSession(it.conversation, it.preview) } }

    override suspend fun latest(): ChatSession? = dao.latest()?.takeIf { it.messageCount > 0 }?.let { toSession(it, null) }

    override suspend fun messages(id: String): List<ChatMessage> = dao.messages(id).map(::toDomain)

    override suspend fun open(id: String): Boolean = switching.withLock {
        if (dao.conversation(id) == null) return@withLock false
        db.withTransaction {
            current.value?.takeIf { it != id }?.let { dao.setEnded(it, Instant.now(clock).toDbTime()) }
            dao.setEnded(id, null)
        }
        current.value = id
        true
    }

    override suspend fun rename(id: String, title: String, source: TitleSource): Boolean {
        val clean = ChatTitles.clip(title)
        if (clean.isEmpty()) return false
        return (if (source == TitleSource.AUTO) dao.setAutoTitle(id, clean) else dao.setUserTitle(id, clean)) > 0
    }

    override suspend fun delete(id: String) = switching.withLock {
        val gone = db.withTransaction {
            val messageIds = dao.messages(id).map { it.id }
            dao.deleteMessages(id)
            dao.deleteConversation(id)
            messageIds
        }
        forgetCheckpoints(gone.toSet())
        if (current.value == id) current.value = null
    }

    override suspend fun appendNote(id: String, text: String) {
        db.withTransaction {
            if (dao.conversation(id) == null) return@withTransaction
            dao.insertMessage(
                ChatMessageEntity(ids.newId(), id, ChatRole.NOTE.name, text, null, null, null, null, Instant.now(clock).toDbTime()),
            )
            dao.countMessage(id)
        }
    }

    override suspend fun awaitingReflection(): List<ReflectionDue> = dao.awaitingReflection().map {
        ReflectionDue(it.id, Instant.parse(checkNotNull(it.endedAt)), it.reflectedAt?.let(Instant::parse), Instant.parse(it.lastMessageAt))
    }

    override suspend fun saveReflection(id: String, summary: ChatSummary?, upTo: Instant) {
        db.withTransaction {
            val last = dao.messages(id).lastOrNull { Instant.parse(it.createdAt) <= upTo }?.id
            dao.setReflected(id, upTo.toDbTime(), summary?.textMasked, summary?.values?.let(MemoryValuesJson::encode), last)
        }
    }

    override suspend fun summary(id: String): ChatSummary? = dao.conversation(id)?.let { row ->
        row.summaryMasked?.let { ChatSummary(it, MemoryValuesJson.decode(row.summaryValues), row.summaryUptoMessageId) }
    }

    override suspend fun saveFold(id: String, summary: ChatSummary, replacing: String?): Boolean =
        dao.setSummary(id, summary.textMasked, MemoryValuesJson.encode(summary.values), checkNotNull(summary.uptoMessageId), replacing) > 0

    override suspend fun endStale() = switching.withLock { dao.endAllExcept(current.value.orEmpty()) }

    override suspend fun deleteBefore(cutoff: Instant): Int = switching.withLock {
        checkpoints?.listFiles()?.filter { it.lastModified() < cutoff.toEpochMilli() }?.forEach { it.delete() }
        val (old, count) = db.withTransaction {
            val old = dao.conversationsBefore(cutoff.toDbTime())
            var count = 0
            for (id in old) {
                count += dao.deleteMessages(id)
                dao.deleteConversation(id)
            }
            old to count
        }
        if (current.value in old) current.value = null
        count
    }

    override suspend fun deleteAll() = switching.withLock {
        db.withTransaction {
            checkpoints?.deleteRecursively()
            dao.deleteAllMessages()
            dao.deleteAllConversations()
        }
        current.value = null
    }

    /** A deleted chat takes its unfinished questions with it: their checkpoints hold what the placeholders stood for. */
    private fun forgetCheckpoints(messageIds: Set<String>) {
        checkpoints?.listFiles()?.forEach { file ->
            val owner = runCatching { JSONObject(file.readText()).optString("messageId") }.getOrNull()
            if (owner in messageIds) file.delete()
        }
    }

    private fun toSession(row: ChatConversationEntity, preview: String?) = ChatSession(
        id = row.id,
        startedAt = Instant.parse(row.startedAt),
        lastMessageAt = Instant.parse(row.lastMessageAt),
        title = row.title,
        titleSource = TitleSource.entries.firstOrNull { it.stored == row.titleSource } ?: TitleSource.AUTO,
        preview = preview?.let { ChatTitles.clip(it, ChatRules.PREVIEW_MAX) },
    )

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
