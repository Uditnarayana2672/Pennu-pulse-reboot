package app.pennypulse.di

import android.content.Context
import app.pennypulse.AppDataEraser
import app.pennypulse.core.data.AppBuild
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.chat.ChatDatabase
import app.pennypulse.domain.chat.ChatRetention
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.port.DataEraser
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
    fun database(@ApplicationContext context: Context): PennyDatabase = PennyDatabase.build(context)

    /** Chats live in their own file so the Drive backup, which copies the main database, never holds them (PP-D69). */
    @Provides @Singleton
    fun chatDatabase(@ApplicationContext context: Context): ChatDatabase = ChatDatabase.build(context)

    @Provides
    fun chatRetention(store: ChatStore, clock: Clock): ChatRetention = ChatRetention(store, clock)

    /** Delete all data touches Drive, the database, the lock and preferences, so it lives here where all four are visible (P8 part F). */
    @Provides
    fun eraser(impl: AppDataEraser): DataEraser = impl

    /** `icon_pack.min_app_build` is compared with this (S-CA-12). */
    @Provides @AppBuild
    fun appBuild(@ApplicationContext context: Context): Int =
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
}
