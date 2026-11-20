package app.pennypulse.di

import app.pennypulse.core.entitlements.DeviceCapability
import app.pennypulse.core.entitlements.EntitlementSource
import app.pennypulse.core.entitlements.UsageSource
import app.pennypulse.debug.DebugEntitlements
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Debug builds only: the gate reads the stand-in, which follows the real entitlement unless a plan is switched on (S6-C15). */
@Module
@InstallIn(SingletonComponent::class)
object GateInputsModule {
    @Provides @Singleton
    fun entitlementSource(debug: DebugEntitlements): EntitlementSource = debug

    @Provides @Singleton
    fun usageSource(debug: DebugEntitlements): UsageSource = debug

    @Provides @Singleton
    fun deviceCapability(debug: DebugEntitlements): DeviceCapability = debug
}
