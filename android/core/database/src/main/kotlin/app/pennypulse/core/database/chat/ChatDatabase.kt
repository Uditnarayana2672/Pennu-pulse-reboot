package app.pennypulse.core.database.chat

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * One chat session (LLD 22 §10.2). [title] is null only for chats from before v2. The summary columns are filled by P16b parts H
 * and I; [summaryValues] holds what the summary's placeholders stand for and never leaves chat.db.
 */
@Entity(
    tableName = "chat_conversation",
    indices = [Index(name = "chat_conversation_last", value = ["last_message_at"])],
)
data class ChatConversationEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "started_at") val startedAt: String,
    @ColumnInfo(name = "last_message_at") val lastMessageAt: String,
    @ColumnInfo(name = "title") val title: String? = null,
    @ColumnInfo(name = "title_source", defaultValue = "auto") val titleSource: String = "auto",
    @ColumnInfo(name = "summary_masked") val summaryMasked: String? = null,
    @ColumnInfo(name = "summary_upto_message_id") val summaryUptoMessageId: String? = null,
    @ColumnInfo(name = "ended_at") val endedAt: String? = null,
    @ColumnInfo(name = "reflected_at") val reflectedAt: String? = null,
    @ColumnInfo(name = "message_count", defaultValue = "0") val messageCount: Int = 0,
    @ColumnInfo(name = "summary_values") val summaryValues: String? = null,
)

/** A history row: the conversation and Penny's last answer in it. */
data class ChatSessionRow(@Embedded val conversation: ChatConversationEntity, @ColumnInfo(name = "preview") val preview: String?)

/**
 * One message. [textMasked] is the version with placeholders kept for history (step 7); [traceJson] the steps, the exact sent
 * payload and the kept list; [visualsJson] a JSON array of visual specs v1; [proposalBatchId] the review form the message made.
 */
@Entity(
    tableName = "chat_message",
    indices = [Index(name = "chat_message_conversation", value = ["conversation_id", "created_at"])],
)
data class ChatMessageEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    @ColumnInfo(name = "role") val role: String,
    @ColumnInfo(name = "text") val text: String,
    @ColumnInfo(name = "text_masked") val textMasked: String?,
    @ColumnInfo(name = "trace_json") val traceJson: String?,
    @ColumnInfo(name = "visuals_json") val visualsJson: String?,
    @ColumnInfo(name = "proposal_batch_id") val proposalBatchId: String?,
    @ColumnInfo(name = "created_at") val createdAt: String,
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_conversation ORDER BY last_message_at DESC, started_at DESC, rowid DESC LIMIT 1")
    suspend fun latest(): ChatConversationEntity?

    @Query("SELECT * FROM chat_conversation WHERE id = :id")
    suspend fun conversation(id: String): ChatConversationEntity?

    /** Newest first, each with Penny's last answer for the history preview. */
    @Query(
        """
        SELECT c.*, (SELECT m.text FROM chat_message m WHERE m.conversation_id = c.id AND m.role = 'ASSISTANT' AND m.text != ''
            ORDER BY m.created_at DESC, m.rowid DESC LIMIT 1) AS preview
        FROM chat_conversation c WHERE c.message_count > 0
        ORDER BY c.last_message_at DESC, c.started_at DESC, c.rowid DESC
        """,
    )
    fun observeSessions(): Flow<List<ChatSessionRow>>

    @Query("SELECT * FROM chat_message WHERE conversation_id = :conversationId ORDER BY created_at, rowid")
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_message WHERE conversation_id = :conversationId ORDER BY created_at, rowid")
    suspend fun messages(conversationId: String): List<ChatMessageEntity>

    @Insert
    suspend fun insertConversation(row: ChatConversationEntity)

    @Query("UPDATE chat_conversation SET last_message_at = :at, message_count = message_count + 1 WHERE id = :id")
    suspend fun touch(id: String, at: String)

    /** A line added to an old chat without counting as activity, so it doesn't restart the 2 months. */
    @Query("UPDATE chat_conversation SET message_count = message_count + 1 WHERE id = :id")
    suspend fun countMessage(id: String)

    /** Ended chats with something said since they were last reflected on. */
    @Query(
        """
        SELECT * FROM chat_conversation WHERE ended_at IS NOT NULL AND message_count > 0
            AND (reflected_at IS NULL OR last_message_at > reflected_at) ORDER BY ended_at, rowid
        """,
    )
    suspend fun awaitingReflection(): List<ChatConversationEntity>

    /** A null summary keeps the one already there. */
    @Query(
        """
        UPDATE chat_conversation SET reflected_at = :upTo, summary_masked = COALESCE(:summary, summary_masked),
            summary_values = CASE WHEN :summary IS NULL THEN summary_values ELSE :values END,
            summary_upto_message_id = CASE WHEN :summary IS NULL THEN summary_upto_message_id ELSE :uptoMessageId END
        WHERE id = :id
        """,
    )
    suspend fun setReflected(id: String, upTo: String, summary: String?, values: String?, uptoMessageId: String?)

    /** A fold's summary, only over the one it was made from (`IS` also matches "no summary yet"). */
    @Query(
        """
        UPDATE chat_conversation SET summary_masked = :summary, summary_values = :values, summary_upto_message_id = :uptoMessageId
        WHERE id = :id AND summary_upto_message_id IS :replacing
        """,
    )
    suspend fun setSummary(id: String, summary: String, values: String, uptoMessageId: String, replacing: String?): Int

    @Query("UPDATE chat_conversation SET ended_at = :at WHERE id = :id")
    suspend fun setEnded(id: String, at: String?)

    /** Chats whose end was never seen (the process died): they ended at their last message. */
    @Query("UPDATE chat_conversation SET ended_at = last_message_at WHERE ended_at IS NULL AND id != :currentId")
    suspend fun endAllExcept(currentId: String)

    /** Penny's title: never over one the user set. */
    @Query("UPDATE chat_conversation SET title = :title WHERE id = :id AND title_source = 'auto'")
    suspend fun setAutoTitle(id: String, title: String): Int

    @Query("UPDATE chat_conversation SET title = :title, title_source = 'user' WHERE id = :id")
    suspend fun setUserTitle(id: String, title: String): Int

    @Insert
    suspend fun insertMessage(row: ChatMessageEntity)

    /** The 2 months count from a chat's last message (P16b Phase 0 Q5-d), so a chat goes as a whole. */
    @Query("SELECT id FROM chat_conversation WHERE last_message_at < :cutoff")
    suspend fun conversationsBefore(cutoff: String): List<String>

    @Query("DELETE FROM chat_message WHERE conversation_id = :conversationId")
    suspend fun deleteMessages(conversationId: String): Int

    @Query("DELETE FROM chat_conversation WHERE id = :id")
    suspend fun deleteConversation(id: String)

    @Query("DELETE FROM chat_message")
    suspend fun deleteAllMessages()

    @Query("DELETE FROM chat_conversation")
    suspend fun deleteAllConversations()
}

/** v1 -> v2 (P16b Phase 0 Q1). */
internal val CHAT_MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            CHAT_V2_STATEMENTS.forEach(db::execSQL)
        }
    }

private val CHAT_V2_STATEMENTS = listOf(
    "ALTER TABLE chat_conversation ADD COLUMN title TEXT",
    "ALTER TABLE chat_conversation ADD COLUMN title_source TEXT NOT NULL DEFAULT 'auto'",
    "ALTER TABLE chat_conversation ADD COLUMN summary_masked TEXT",
    "ALTER TABLE chat_conversation ADD COLUMN summary_upto_message_id TEXT",
    "ALTER TABLE chat_conversation ADD COLUMN ended_at TEXT",
    "ALTER TABLE chat_conversation ADD COLUMN reflected_at TEXT",
    "ALTER TABLE chat_conversation ADD COLUMN message_count INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE chat_conversation ADD COLUMN summary_values TEXT",
    "UPDATE chat_conversation SET message_count = (SELECT COUNT(*) FROM chat_message WHERE conversation_id = chat_conversation.id)",
    // v1 kept an empty row for "New chat"; empty chats are no longer saved.
    "DELETE FROM chat_conversation WHERE message_count = 0",
    // Chats from before this version are over, and are never sent for reflection.
    "UPDATE chat_conversation SET ended_at = last_message_at, reflected_at = last_message_at",
)

/**
 * The chat history, in its own file `chat.db` (LLD 11 §2). The Drive backup copies [app.pennypulse.core.database.PennyDatabase]
 * only, so chats are left out by construction (PP-D69).
 */
@Database(version = ChatDatabase.VERSION, exportSchema = true, entities = [ChatConversationEntity::class, ChatMessageEntity::class])
abstract class ChatDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        const val VERSION = 2
        const val FILE_NAME = "chat.db"

        fun build(context: Context, name: String = FILE_NAME): ChatDatabase =
            Room.databaseBuilder(context.applicationContext, ChatDatabase::class.java, name).addMigrations(CHAT_MIGRATION_1_2).build()

        fun inMemory(context: Context): ChatDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, ChatDatabase::class.java).allowMainThreadQueries().build()
    }
}
