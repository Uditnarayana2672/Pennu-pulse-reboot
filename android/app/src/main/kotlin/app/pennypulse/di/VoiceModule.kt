package app.pennypulse.di

import android.content.Context
import android.os.SystemClock
import app.pennypulse.core.config.ConfigRepository
import app.pennypulse.core.voice.FileVoiceModelStore
import app.pennypulse.core.voice.ModelDelivery
import app.pennypulse.core.voice.SherpaSelfTester
import app.pennypulse.core.voice.VoiceHost
import app.pennypulse.core.voice.VoiceModelInstaller
import app.pennypulse.core.voice.VoiceModelLocator
import app.pennypulse.core.voice.VoiceModelStore
import app.pennypulse.core.voice.VoiceSelfTester
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.voice.ConfigVoiceManifest
import app.pennypulse.voice.HttpModelDelivery
import app.pennypulse.voice.VoiceDownloads
import app.pennypulse.voice.voiceDeviceFacts
import app.pennypulse.voice.voiceModelRoot
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.util.concurrent.Executors
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher

/**
 * The voice model's install and load (P14 part C). The gate is asked on every load and before every download (S8-C4), never a plan name.
 * The engine switch and the mic come in part E; this module only holds the model and puts it in place.
 */
@Module
@InstallIn(SingletonComponent::class)
object VoiceModule {
    @Provides @Singleton
    fun store(@ApplicationContext context: Context): VoiceModelStore = FileVoiceModelStore(File(voiceModelRoot(context), "record.properties"))

    @Provides @Singleton
    fun delivery(): ModelDelivery = HttpModelDelivery()

    @Provides @Singleton
    fun selfTester(): VoiceSelfTester =
        SherpaSelfTester(Executors.newSingleThreadExecutor { Thread(it, "pp-voice-selftest") }.asCoroutineDispatcher(), SystemClock::elapsedRealtimeNanos)

    @Provides @Singleton
    fun locator(@ApplicationContext context: Context, store: VoiceModelStore, gate: FeatureGate): VoiceModelLocator =
        VoiceModelLocator(voiceModelRoot(context), store) { gate.canUse(FeatureKeys.VOICE_LOCAL) }

    @Provides @Singleton
    fun host(locator: VoiceModelLocator): VoiceHost = VoiceHost(CoroutineScope(SupervisorJob() + Dispatchers.Default), locator::files)

    @Provides @Singleton
    @Suppress("LongParameterList")
    fun installer(
        @ApplicationContext context: Context,
        store: VoiceModelStore,
        delivery: ModelDelivery,
        tester: VoiceSelfTester,
        gate: FeatureGate,
        host: VoiceHost,
    ): VoiceModelInstaller =
        VoiceModelInstaller(
            root = voiceModelRoot(context),
            store = store,
            delivery = delivery,
            tester = tester,
            deviceFacts = { voiceDeviceFacts(context) },
            gate = { gate.canUse(FeatureKeys.VOICE_LOCAL) },
            appVersion = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt(),
            releaseVoice = host::release,
            io = Dispatchers.IO,
        )

    @Provides @Singleton
    fun manifests(config: ConfigRepository): ConfigVoiceManifest = ConfigVoiceManifest(config)

    @Provides @Singleton
    fun downloads(@ApplicationContext context: Context, installer: VoiceModelInstaller): VoiceDownloads = VoiceDownloads(context, installer)
}
