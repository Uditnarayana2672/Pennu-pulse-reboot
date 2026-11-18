package app.pennypulse.core.database.chat

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** One conversation (LLD 11 §2). A new one starts after 6 hours idle or on "New chat". */
@Entity(
    tableName = "chat_conversation",
    indices = [Index(name = "chat_conversation_last", value = ["last_message_at"])],
)
data class ChatConversationEntity(
    @PrimaryKey @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "started_at") val startedAt: String,
    @ColumnInfo(name = "last_message_at") val lastMessageAt: String,
)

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

    @Query("SELECT * FROM chat_conversation ORDER BY last_message_at DESC, started_at DESC, rowid DESC LIMIT 1")
    fun observeLatest(): Flow<ChatConversationEntity?>

    @Query("SELECT * FROM chat_message WHERE conversation_id = :conversationId ORDER BY created_at, rowid")
    fun observeMessages(conversationId: String): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insertConversation(row: ChatConversationEntity)

    @Query("UPDATE chat_conversation SET last_message_at = :at WHERE id = :id")
    suspend fun touch(id: String, at: String)

    @Insert
    suspend fun insertMessage(row: ChatMessageEntity)

    @Query("DELETE FROM chat_message WHERE created_at < :cutoff")
    suspend fun deleteMessagesBefore(cutoff: String): Int

    /** Conversations with no messages left, except the newest one (it may be a "New chat" waiting for its first message). */
    @Query(
        """
        DELETE FROM chat_conversation WHERE id NOT IN (SELECT DISTINCT conversation_id FROM chat_message)
            AND id != COALESCE((SELECT id FROM chat_conversation ORDER BY last_message_at DESC, started_at DESC, rowid DESC LIMIT 1), '')
        """,
    )
    suspend fun deleteEmptyConversations()

    @Query("DELETE FROM chat_message")
    suspend fun deleteAllMessages()

    @Query("DELETE FROM chat_conversation")
    suspend fun deleteAllConversations()
}

/**
 * The chat history, in its own file `chat.db` (LLD 11 §2). The Drive backup copies [app.pennypulse.core.database.PennyDatabase]
 * only, so chats are left out by construction (PP-D69). Version 1.
 */
@Database(version = ChatDatabase.VERSION, exportSchema = true, entities = [ChatConversationEntity::class, ChatMessageEntity::class])
abstract class ChatDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        const val VERSION = 1
        const val FILE_NAME = "chat.db"

        fun build(context: Context): ChatDatabase = Room.databaseBuilder(context.applicationContext, ChatDatabase::class.java, FILE_NAME).build()

        fun inMemory(context: Context): ChatDatabase =
            Room.inMemoryDatabaseBuilder(context.applicationContext, ChatDatabase::class.java).allowMainThreadQueries().build()
    }
}
