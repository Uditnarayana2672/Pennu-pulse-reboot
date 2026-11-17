package app.pennypulse.core.config

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first

/** The few facts about the cached config that must survive a restart: highest accepted version, ETag, last check. */
class ConfigState(private val store: DataStore<Preferences>) {
    suspend fun version(): Long = store.data.first()[VERSION] ?: 0L

    suspend fun etag(): String? = store.data.first()[ETAG]

    suspend fun lastCheckedAt(): Long? = store.data.first()[CHECKED]

    suspend fun accepted(version: Long, etag: String?) = store.edit {
        it[VERSION] = version
        if (etag != null) it[ETAG] = etag else it.remove(ETAG)
    }

    suspend fun checked(atMillis: Long) = store.edit { it[CHECKED] = atMillis }

    private companion object {
        val VERSION = longPreferencesKey("config_version")
        val ETAG = stringPreferencesKey("config_etag")
        val CHECKED = longPreferencesKey("config_checked_at")
    }
}
