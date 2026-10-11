package app.pennypulse.di

import android.content.Context
import app.pennypulse.core.database.PennyDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.ZoneId
import javax.inject.Singleton

/** The injected Clock and ZoneId every use case takes (CLAUDE.md rule 5). Tests replace this module. */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun clock(): Clock = Clock.systemDefaultZone()

    @Provides
    fun zone(clock: Clock): ZoneId = clock.zone

    @Provides @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): PennyDatabase = PennyDatabase.build(context)
}
