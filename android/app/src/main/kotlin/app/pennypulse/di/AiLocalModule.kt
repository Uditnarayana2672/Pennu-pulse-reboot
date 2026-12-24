package app.pennypulse.di

import android.content.Context
import app.pennypulse.ailocal.AndroidModelStorage
import app.pennypulse.ailocal.FileLocalModelStore
import app.pennypulse.core.ai.harness.CloudReadiness
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.harness.LocalModelReady
import app.pennypulse.core.ai.harness.Router
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.harness.UnderstandingValidator
import app.pennypulse.core.ai.models.ModelRouter
import app.pennypulse.core.ai.workflow.WorkflowLibrary
import app.pennypulse.core.aicloud.CloudUnderstanderFactory
import app.pennypulse.core.ailocal.LocalFirstUnderstanders
import app.pennypulse.core.ailocal.LocalModelInstaller
import app.pennypulse.core.ailocal.LocalModelStore
import app.pennypulse.core.ailocal.LocalPath
import app.pennypulse.core.ailocal.ModelHost
import app.pennypulse.core.ailocal.ModelRuntime
import app.pennypulse.core.ailocal.ModelStorage
import app.pennypulse.core.ailocal.PennyNoteReader
import app.pennypulse.core.ailocal.RuleModelRuntime
import app.pennypulse.core.ailocal.RuntimeRegistry
import app.pennypulse.core.ailocal.SelfTest
import app.pennypulse.core.ailocal.WordHistory
import app.pennypulse.core.config.ConfigRepository
import app.pennypulse.core.voice.VoiceHost
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.localmodel.NoteCloudAccess
import app.pennypulse.domain.localmodel.NoteReader
import app.pennypulse.domain.localmodel.TextModelController
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.rules.RuleStatsReader
import app.pennypulse.rules.NoteTokenizer
import app.pennypulse.textmodel.ConfigTextManifest
import app.pennypulse.textmodel.MediaPipeRuntime
import app.pennypulse.textmodel.TextDownloadState
import app.pennypulse.textmodel.TextModelControllerImpl
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.time.Clock
import java.util.UUID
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
    fun runtime(@ApplicationContext context: Context, voice: VoiceHost): ModelRuntime {
        // The rule model (a debug stand-in) claims its own header; any other file is the text model's MediaPipe bundle.
        val registry = RuntimeRegistry(listOf(RuleModelRuntime::reads to RuleModelRuntime, { _: File -> true } to MediaPipeRuntime(context)))
        // Never two ONNX models resident (S8-C7, Phase 0 answer p): the voice model leaves memory before the understanding model loads.
        return registry.afterReleasing { voice.release() }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Provides
    @Singleton
    fun host(runtime: ModelRuntime): ModelHost =
        ModelHost(
            runtime,
            CoroutineScope(SupervisorJob() + Dispatchers.Default),
            Dispatchers.Default.limitedParallelism(1),
            // A small LLM on a phone CPU reads a line in about a second, more on older phones; the 2 s rule-model limit is too tight.
            limitMs = LLM_LIMIT_MS,
        )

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
    fun textManifest(config: ConfigRepository): ConfigTextManifest = ConfigTextManifest(config)

    @Provides @Singleton
    fun textDownload(): TextDownloadState = TextDownloadState()

    @Provides @Singleton
    @Suppress("LongParameterList")
    fun textModel(
        @ApplicationContext context: Context,
        manifests: ConfigTextManifest,
        store: LocalModelStore,
        installer: LocalModelInstaller,
        gate: FeatureGate,
        download: TextDownloadState,
    ): TextModelController = TextModelControllerImpl(context, manifests, store, installer, gate, download)

    /** Home's note box: read on the phone, and by Penny cloud what the phone can't finish (Udit, 22 Dec 2026). */
    @Provides @Singleton
    @Suppress("LongParameterList")
    fun noteReader(
        context: HarnessContext,
        path: LocalPath,
        cloud: CloudUnderstanderFactory,
        workflows: WorkflowLibrary,
        gate: FeatureGate,
        ids: IdGenerator,
        history: WordHistory,
    ): NoteReader = PennyNoteReader(
        context,
        path,
        cloud.forLogging(),
        UnderstandingValidator(workflows, gate),
        Router(ids),
        { UUID.randomUUID().toString().replace("-", "") },
        history,
    )

    @Provides @Singleton
    fun noteCloudAccess(context: HarnessContext, path: LocalPath): NoteCloudAccess =
        NoteCloudAccess { path.cloudAllowed() && context.snapshot().cloud != CloudReadiness.NEEDS_SIGN_IN }

    /** The mistake check's own statistics, read the other way round: the category most of this person's entries with a word went to. */
    @Provides @Singleton
    fun wordHistory(stats: RuleStatsReader): WordHistory = WordHistory { words ->
        val keywords = words.associateWith { NoteTokenizer.tokenize(it).keywords.singleOrNull() }
        val rows = stats.keywordCategories(keywords.values.filterNotNull()).groupBy { it.keyword }
        keywords.mapNotNull { (word, keyword) ->
            val mine = rows[keyword].orEmpty()
            val top = mine.maxWithOrNull(compareBy({ it.count }, { it.lastSeenAt })) ?: return@mapNotNull null
            LearnedHint(word, top.categoryId).takeIf { top.count * 2 > mine.sumOf { it.count } }
        }
    }

    @Provides @Singleton
    fun understanders(path: LocalPath, cloud: CloudUnderstanderFactory): UnderstanderFactory = LocalFirstUnderstanders(path, cloud)
}

private const val LLM_LIMIT_MS = 8_000L

/** A runtime that first runs [release] (frees the voice model) and then loads, so two ONNX models are never resident together (S8-C7). */
internal fun ModelRuntime.afterReleasing(release: suspend () -> Unit): ModelRuntime {
    val inner = this
    return ModelRuntime { file ->
        release()
        inner.load(file)
    }
}
