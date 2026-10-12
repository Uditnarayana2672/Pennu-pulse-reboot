package app.pennypulse.core.backup

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class BackupBindings {
    @Binds abstract fun drive(impl: GoogleDriveTransport): DriveTransport

    @Binds abstract fun settings(impl: BackupPreferences): BackupSettings
}
