package app.pennypulse.di

import app.pennypulse.core.entitlements.AssumedCapable
import app.pennypulse.core.entitlements.DeviceCapability
import app.pennypulse.core.entitlements.EntitlementRepository
import app.pennypulse.core.entitlements.EntitlementSource
import app.pennypulse.core.entitlements.UsageSource
import app.pennypulse.core.entitlements.UsageTracker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Internal and release builds: the gate reads the real, server-signed entitlement. This file is compiled into release and
 * internal only; debug has its own copy in src/debug that adds the plan switcher (S6-C15).
 */
@Module
@InstallIn(SingletonComponent::class)
object GateInputsModule {
    @Provides @Singleton
    fun entitlementSource(repository: EntitlementRepository): EntitlementSource = repository

    @Provides @Singleton
    fun usageSource(tracker: UsageTracker): UsageSource = tracker

    @Provides @Singleton
    fun deviceCapability(): DeviceCapability = AssumedCapable
}
