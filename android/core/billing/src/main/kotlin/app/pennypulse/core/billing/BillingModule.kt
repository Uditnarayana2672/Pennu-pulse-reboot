package app.pennypulse.core.billing

import android.content.Context
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.entitlements.EntitlementApplier
import app.pennypulse.domain.gate.FeatureGate
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@Module
@InstallIn(SingletonComponent::class)
object BillingModule {
    @Provides @Singleton
    fun gateway(@ApplicationContext context: Context): PlayGateway = BillingClientGateway(context)

    @Provides @Singleton
    fun prefs(@ApplicationContext context: Context): BillingPrefs = SharedPreferencesBillingPrefs(context)

    @Provides @Singleton
    fun service(
        gateway: PlayGateway,
        auth: AuthSession,
        client: ServerClient,
        applier: EntitlementApplier,
        gate: FeatureGate,
        prefs: BillingPrefs,
        integrity: IntegrityTokenSource,
    ): BillingService = BillingService(gateway, auth, client, applier, gate, prefs, integrity, CoroutineScope(SupervisorJob() + Dispatchers.Default))

    @Provides @Singleton
    fun port(service: BillingService): BillingPort = service
}
