package app.pennypulse.core.auth

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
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
import kotlinx.coroutines.runBlocking

/** [ServerConfig] is provided by :app (it knows the build). */
@Module
@InstallIn(SingletonComponent::class)
object AuthModule {
    @Provides @Singleton
    fun http(): ServerHttp = UrlConnectionServerHttp()

    @Provides @Singleton
    fun sessionStore(@ApplicationContext context: Context): SessionStore = DataStoreSessionStore(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
            File(context.filesDir, "auth/session.preferences_pb").also { it.parentFile?.mkdirs() }
        },
        KeystoreSecretBox(),
    )

    @Provides @Singleton
    fun integrity(@ApplicationContext context: Context): IntegrityTokenSource = PlayIntegritySource(context)

    @Provides @Singleton
    fun authSession(
        config: ServerConfig,
        http: ServerHttp,
        integrity: IntegrityTokenSource,
        store: SessionStore,
        clock: Clock,
    ): AuthSession = DefaultAuthSession(
        config = config,
        http = http,
        google = CredentialManagerGoogleId(config.googleWebClientId),
        integrity = integrity,
        store = store,
        clock = clock,
        // One small read at start-up so the first screen already knows whether the user is signed in.
        initial = runBlocking { store.read() },
    )

    @Provides @Singleton
    fun serverClient(config: ServerConfig, http: ServerHttp, auth: AuthSession): ServerClient = ServerClient(config, http, auth)

    @Provides @Singleton
    fun accountApi(client: ServerClient, auth: AuthSession): AccountApi = AccountApi(client, auth)
}
