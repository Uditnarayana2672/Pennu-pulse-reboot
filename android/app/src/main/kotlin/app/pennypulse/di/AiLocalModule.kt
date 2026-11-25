package app.pennypulse.di

import android.content.Context
import app.pennypulse.ailocal.AndroidModelStorage
import app.pennypulse.ailocal.FileLocalModelStore
import app.pennypulse.core.ai.harness.LocalModelReady
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.models.ModelRouter
import app.pennypulse.core.aicloud.CloudUnderstanderFactory
import app.pennypulse.core.ailocal.LocalFirstUnderstanders
import app.pennypulse.core.ailocal.LocalModelInstaller
import app.pennypulse.core.ailocal.LocalModelStore
import app.pennypulse.core.ailocal.LocalPath
import app.pennypulse.core.ailocal.ModelHost
import app.pennypulse.core.ailocal.ModelRuntime
import app.pennypulse.core.ailocal.ModelStorage
import app.pennypulse.core.ailocal.RuleModelRuntime
import app.pennypulse.core.ailocal.RuntimeRegistry
import app.pennypulse.core.ailocal.SelfTest
import app.pennypulse.core.voice.VoiceHost
import app.pennypulse.domain.gate.FeatureGate
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob

/**
 * The local-model path (P13 part I, S7-C13): the runtime registry (the rule model only, until a real runtime is approved), the model
 * host on one inference thread, the install and self-test, and the understanders the harness uses: local first, then the cloud when
 * the gate allows it.
 */
@Module
@InstallIn(SingletonComponent::class)
object AiLocalModule {
    @Provides @Singleton
    fun runtime(voice: VoiceHost): ModelRuntime {
        val registry = RuntimeRegistry(listOf(RuleModelRuntime::reads to RuleModelRuntime))
        // Never two ONNX models resident (S8-C7, Phase 0 answer p): the voice model leaves memory before the understanding model loads.
        return registry.afterReleasing { voice.release() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Provides
    @Singleton
    fun host(runtime: ModelRuntime): ModelHost =
        ModelHost(runtime, CoroutineScope(SupervisorJob() + Dispatchers.Default), Dispatchers.Default.limitedParallelism(1))

    @Provides @Singleton
    fun store(@ApplicationContext context: Context): LocalModelStore = FileLocalModelStore(context)

    @Provides @Singleton
    fun storage(@ApplicationContext context: Context): ModelStorage = AndroidModelStorage(context)

    @Provides @Singleton
    fun installer(store: LocalModelStore, storage: ModelStorage, runtime: ModelRuntime, host: ModelHost, clock: Clock): LocalModelInstaller =
        LocalModelInstaller(store, storage, runtime, host, SelfTest(clock))

    @Provides @Singleton
    fun localPath(store: LocalModelStore, host: ModelHost, gate: FeatureGate, router: ModelRouter): LocalPath = LocalPath(store, host, gate, router = router)

    @Provides @Singleton
    fun localReady(path: LocalPath): LocalModelReady = path

    @Provides @Singleton
    fun understanders(path: LocalPath, cloud: CloudUnderstanderFactory): UnderstanderFactory = LocalFirstUnderstanders(path, cloud)
}

/** A runtime that first runs [release] (frees the voice model) and then loads, so two ONNX models are never resident together (S8-C7). */
internal fun ModelRuntime.afterReleasing(release: suspend () -> Unit): ModelRuntime {
    val inner = this
    return ModelRuntime { file ->
        release()
        inner.load(file)
    }
}
