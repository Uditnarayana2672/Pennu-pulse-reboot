package app.pennypulse.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import app.pennypulse.core.database.entity.BehaviourDismissalEntity
import app.pennypulse.core.database.entity.BehaviourLabelEntity
import app.pennypulse.core.database.entity.SpendPreferenceEntity
import kotlinx.coroutines.flow.Flow

/** The user's spending choices (Room v7). Saving over a unique key replaces the row, a removed one included; removal is soft. */
@Dao
interface ChoiceDao {
    @Query("SELECT * FROM spend_preference WHERE deleted_at IS NULL ORDER BY updated_at DESC, id")
    suspend fun preferences(): List<SpendPreferenceEntity>

    @Query("SELECT * FROM behaviour_label WHERE deleted_at IS NULL ORDER BY updated_at DESC, id")
    suspend fun labels(): List<BehaviourLabelEntity>

    @Query("SELECT * FROM behaviour_dismissal WHERE deleted_at IS NULL ORDER BY created_at DESC, id")
    suspend fun dismissals(): List<BehaviourDismissalEntity>

    /** Emits on any change to one of the three tables. */
    @Query(
        "SELECT (SELECT COUNT(*) || IFNULL(MAX(updated_at), '') || COUNT(deleted_at) FROM spend_preference) || " +
            "(SELECT COUNT(*) || IFNULL(MAX(updated_at), '') || COUNT(deleted_at) FROM behaviour_label) || " +
            "(SELECT COUNT(*) || IFNULL(MAX(created_at), '') || COUNT(deleted_at) FROM behaviour_dismissal)",
    )
    fun changes(): Flow<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: SpendPreferenceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: BehaviourLabelEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: BehaviourDismissalEntity)

    @Query(
        "UPDATE spend_preference SET deleted_at = :at, updated_at = :at " +
            "WHERE target_kind = :targetKind AND target = :target AND scope = :scope AND deleted_at IS NULL",
    )
    suspend fun deletePreference(targetKind: String, target: String, scope: String, at: String)

    @Query("UPDATE behaviour_label SET deleted_at = :at, updated_at = :at WHERE signature = :signature AND kind = :kind AND deleted_at IS NULL")
    suspend fun deleteLabel(signature: String, kind: String, at: String)

    @Query("UPDATE behaviour_dismissal SET deleted_at = :at WHERE signature = :signature AND deleted_at IS NULL")
    suspend fun deleteDismissal(signature: String, at: String)

    @Query("UPDATE spend_preference SET deleted_at = :at, updated_at = :at WHERE deleted_at IS NULL")
    suspend fun clearPreferences(at: String)

    @Query("UPDATE behaviour_label SET deleted_at = :at, updated_at = :at WHERE deleted_at IS NULL")
    suspend fun clearLabels(at: String)

    @Query("UPDATE behaviour_dismissal SET deleted_at = :at WHERE deleted_at IS NULL")
    suspend fun clearDismissals(at: String)

    @Transaction
    suspend fun clearAll(at: String) {
        clearPreferences(at)
        clearLabels(at)
        clearDismissals(at)
    }
}
