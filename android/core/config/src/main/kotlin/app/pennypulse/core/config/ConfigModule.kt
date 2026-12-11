package app.pennypulse.core.config

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.pennypulse.domain.affordability.AffordRulesSource
import app.pennypulse.domain.behaviour.BehaviourRulesSource
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.formats.ConfigVerifier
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

@Module
@InstallIn(SingletonComponent::class)
object ConfigModule {
    @Provides @Singleton
    fun log(): ConfigLog = ConfigLog { Log.i("PennyConfig", it) }

    /** The store is built here and never exposed as a binding: the app lock already provides its own DataStore. */
    @Provides @Singleton
    fun state(@ApplicationContext context: Context): ConfigState = ConfigState(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
            File(context.filesDir, "config/state.preferences_pb").also { it.parentFile?.mkdirs() }
        },
    )

    @Provides @Singleton
    fun cache(@ApplicationContext context: Context): ConfigCache = ConfigCache(File(context.filesDir, "config"))

    @Provides @Singleton
    fun repository(
        @ApplicationContext context: Context,
        cache: ConfigCache,
        state: ConfigState,
        log: ConfigLog,
    ): ConfigRepository = ConfigRepository(
        verifier = ConfigVerifier(PinnedKeys.keys),
        cache = cache,
        state = state,
        bundled = { runCatching { context.assets.open(BUNDLED_ASSET).use { it.readBytes().decodeToString() } }.getOrNull() },
        channel = BuildConfig.CONFIG_CHANNEL,
        log = log,
    )

    @Provides @Singleton
    fun refresher(repository: ConfigRepository, state: ConfigState, clock: Clock, log: ConfigLog): ConfigRefresher =
        ConfigRefresher(repository, state, HttpsConfigHttp(), BuildConfig.CONFIG_URL, clock, log)

    /** The content library: the signed config's `content` section, with the copy bundled in the app as the fallback (S4-C5). */
    @Provides @Singleton
    fun content(@ApplicationContext context: Context, repository: ConfigRepository): ContentSource =
        ContentRepository(repository) { context.assets.open(BUNDLED_CONTENT).use { it.readBytes().decodeToString() } }

    @Provides @Singleton
    fun plans(provider: PlansProvider): PlansSource = provider

    @Provides @Singleton
    fun allowance(gate: ConfigFeatureGate): AllowanceSource = gate

    @Provides @Singleton
    fun behaviour(repository: ConfigRepository): BehaviourRulesSource = ConfigBehaviourRules(repository)

    @Provides @Singleton
    fun afford(repository: ConfigRepository): AffordRulesSource = ConfigAffordRules(repository)

    private const val BUNDLED_ASSET = "config/bundled.json"
    private const val BUNDLED_CONTENT = "content/bundled.json"
}
