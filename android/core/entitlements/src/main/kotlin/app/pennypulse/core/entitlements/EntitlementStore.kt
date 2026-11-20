package app.pennypulse.core.entitlements

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/** What is kept between runs (S6-C19: DataStore): the signed token, the time anchor and the allowance. */
data class StoredEntitlement(val tokenJson: String?, val anchor: TimeAnchor, val usage: Usage?) {
    companion object {
        val EMPTY = StoredEntitlement(null, TimeAnchor.NONE, null)
    }
}

interface EntitlementStore {
    suspend fun read(): StoredEntitlement

    suspend fun writeToken(tokenJson: String?)

    suspend fun writeAnchor(anchor: TimeAnchor)

    suspend fun writeUsage(usage: Usage?)

    suspend fun clear()
}

class DataStoreEntitlementStore(private val store: DataStore<Preferences>) : EntitlementStore {
    override suspend fun read(): StoredEntitlement {
        val p = store.data.first()
        val usage = p[USED]?.let { used ->
            val resetsOn = p[RESETS_ON]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@let null
            Usage(used, p[LIMIT]?.takeIf { it >= 0 }, resetsOn)
        }
        val anchor = TimeAnchor(p[SERVER] ?: 0, p[ELAPSED] ?: 0, p[BOOT].orEmpty(), p[HIGHEST] ?: 0)
        return StoredEntitlement(p[TOKEN], anchor, usage)
    }

    override suspend fun writeToken(tokenJson: String?) {
        store.edit { if (tokenJson != null) it[TOKEN] = tokenJson else it.remove(TOKEN) }
    }

    override suspend fun writeAnchor(anchor: TimeAnchor) {
        store.edit {
            it[SERVER] = anchor.serverMillis
            it[ELAPSED] = anchor.elapsedMillis
            it[BOOT] = anchor.bootId
            it[HIGHEST] = anchor.highestWallMillis
        }
    }

    override suspend fun writeUsage(usage: Usage?) {
        store.edit {
            if (usage == null) {
                it.remove(USED)
                it.remove(LIMIT)
                it.remove(RESETS_ON)
            } else {
                it[USED] = usage.used
                it[LIMIT] = usage.limit ?: -1
                it[RESETS_ON] = usage.resetsOn.toString()
            }
        }
    }

    override suspend fun clear() {
        // The time anchor is kept: signing out must not let the phone's date be set back.
        store.edit {
            it.remove(TOKEN)
            it.remove(USED)
            it.remove(LIMIT)
            it.remove(RESETS_ON)
        }
    }

    private companion object {
        val TOKEN = stringPreferencesKey("token_json")
        val SERVER = longPreferencesKey("anchor_server")
        val ELAPSED = longPreferencesKey("anchor_elapsed")
        val BOOT = stringPreferencesKey("anchor_boot")
        val HIGHEST = longPreferencesKey("anchor_highest_wall")
        val USED = intPreferencesKey("usage_used")
        val LIMIT = intPreferencesKey("usage_limit")
        val RESETS_ON = stringPreferencesKey("usage_resets_on")
    }
}
