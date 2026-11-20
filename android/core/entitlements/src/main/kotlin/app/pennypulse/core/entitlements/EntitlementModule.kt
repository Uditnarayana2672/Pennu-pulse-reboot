package app.pennypulse.core.entitlements

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.ServerClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class AndroidMonotonic(private val context: Context) : Monotonic {
    override fun elapsedMillis(): Long = SystemClock.elapsedRealtime()

    override fun bootId(): String = Settings.Global.getInt(context.contentResolver, "boot_count", 0).toString()
}

/**
 * Provides the concrete classes. The ports (EntitlementSource, UsageSource, DeviceCapability) are bound in :app, per build
 * type, because debug builds swap in a stand-in that internal and release builds must not contain (S6-C15).
 */
@Module
@InstallIn(SingletonComponent::class)
object EntitlementModule {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides @Singleton
    fun store(@ApplicationContext context: Context): EntitlementStore = DataStoreEntitlementStore(
        PreferenceDataStoreFactory.create(scope = scope) {
            File(context.filesDir, "entitlement/state.preferences_pb").also { it.parentFile?.mkdirs() }
        },
    )

    @Provides @Singleton
    fun stored(store: EntitlementStore): StoredEntitlement = runBlocking { store.read() } // one small read at start-up

    @Provides @Singleton
    fun trustedTime(@ApplicationContext context: Context, clock: Clock, stored: StoredEntitlement, store: EntitlementStore): TrustedTime =
        TrustedTime(clock, AndroidMonotonic(context), stored.anchor) { anchor -> scope.launch { store.writeAnchor(anchor) } }

    @Provides @Singleton
    fun usageTracker(stored: StoredEntitlement, store: EntitlementStore): UsageTracker =
        UsageTracker(stored.usage) { usage -> scope.launch { store.writeUsage(usage) } }

    @Provides @Singleton
    fun repository(
        stored: StoredEntitlement,
        store: EntitlementStore,
        client: ServerClient,
        auth: AuthSession,
        time: TrustedTime,
        usage: UsageTracker,
    ): EntitlementRepository {
        val verifier = EntitlementVerifier(PinnedEntKeys.keys)
        val initial = stored.tokenJson?.let { (verifier.verify(it) as? Verified.Ok)?.entitlement } // checked again at every start
        return EntitlementRepository(verifier, store, client, auth, time, usage, initial)
    }

    @Provides @Singleton
    fun applier(repository: EntitlementRepository): EntitlementApplier = repository

    @Provides @Singleton
    fun sync(auth: AuthSession, repository: EntitlementRepository): EntitlementSync = EntitlementSync(auth, repository, scope)
}
