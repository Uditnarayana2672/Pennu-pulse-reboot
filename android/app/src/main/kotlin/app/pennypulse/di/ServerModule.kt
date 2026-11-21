package app.pennypulse.di

import app.pennypulse.BuildConfig
import app.pennypulse.core.aicloud.AppVersion
import app.pennypulse.core.auth.ServerConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Where the thin server is (S6-C1) and which Google client the sign-in is for; both come from the build. */
@Module
@InstallIn(SingletonComponent::class)
object ServerModule {
    @Provides @Singleton
    fun serverConfig(): ServerConfig = ServerConfig(BuildConfig.SERVER_URL, BuildConfig.GOOGLE_WEB_CLIENT_ID)

    /** Sent in the cloud request context, for the question log (PP-D91). */
    @Provides
    fun appVersion(): AppVersion = AppVersion(BuildConfig.VERSION_NAME)
}
