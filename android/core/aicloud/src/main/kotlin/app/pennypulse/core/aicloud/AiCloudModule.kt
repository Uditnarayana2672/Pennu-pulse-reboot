package app.pennypulse.core.aicloud

import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.entitlements.UsageTracker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.util.UUID
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AiCloudModule {
    @Provides @Singleton
    fun asker(auth: AuthSession, client: ServerClient, integrity: IntegrityTokenSource, usage: UsageTracker, clock: Clock): CloudAsker =
        DefaultCloudAsker(auth, client, integrity, usage, clock) { UUID.randomUUID().toString() }
}
