package app.pennypulse.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import app.pennypulse.domain.repo.AppLockRepository
import app.pennypulse.domain.repo.CategoryRepository
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.repo.OnboardingRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.util.UUID
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The running build's version code, compared with `icon_pack.min_app_build`. Provided by :app. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class AppBuild

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {
    @Binds abstract fun categories(impl: RoomCategoryRepository): CategoryRepository

    @Binds abstract fun onboarding(impl: RoomOnboardingRepository): OnboardingRepository

    @Binds abstract fun icons(impl: RoomIconCatalogRepository): IconCatalogRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DataProviders {
    @Provides
    fun ids(): IdGenerator = IdGenerator { UUID.randomUUID().toString() }

    @Provides @Singleton
    fun appLockDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
            context.preferencesDataStoreFile("app_lock")
        }

    @Provides @Singleton @ThemeDataStore
    fun themeDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
            context.preferencesDataStoreFile("theme")
        }

    @Provides @Singleton
    fun appLock(store: DataStore<Preferences>, clock: Clock): AppLockRepository = PreferencesAppLockRepository(store, clock)
}
