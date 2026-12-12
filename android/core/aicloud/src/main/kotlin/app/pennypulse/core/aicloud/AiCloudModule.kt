package app.pennypulse.core.aicloud

import android.content.Context
import app.pennypulse.core.actions.ActionCatalog
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.actions.affordability.AffordAdviceLog
import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.actions.settings.ChatSettings
import app.pennypulse.core.ai.afford.AffordDialogue
import app.pennypulse.core.ai.afford.AffordWriter
import app.pennypulse.core.ai.context.ContextBudget
import app.pennypulse.core.ai.context.ContextBuilder
import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.core.ai.context.TurnCodec
import app.pennypulse.core.ai.harness.ActionEntryDesk
import app.pennypulse.core.ai.harness.ChatSessionManager
import app.pennypulse.core.ai.harness.ChatSettingsDesk
import app.pennypulse.core.ai.harness.ChatTaskRunner
import app.pennypulse.core.ai.harness.ContentTemplates
import app.pennypulse.core.ai.harness.EntryDesk
import app.pennypulse.core.ai.harness.GroupedQuestions
import app.pennypulse.core.ai.harness.Harness
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.harness.HarnessVoiceIntake
import app.pennypulse.core.ai.harness.LocalModelReady
import app.pennypulse.core.ai.harness.ProposalDesk
import app.pennypulse.core.ai.harness.ReviewDesk
import app.pennypulse.core.ai.harness.Router
import app.pennypulse.core.ai.harness.SettingsDesk
import app.pennypulse.core.ai.harness.SpendChoiceDesk
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.harness.UnderstandingValidator
import app.pennypulse.core.ai.loop.AgentLoop
import app.pennypulse.core.ai.loop.AgentModel
import app.pennypulse.core.ai.loop.LedgerStore
import app.pennypulse.core.ai.loop.LoopLimits
import app.pennypulse.core.ai.memory.AdviceBook
import app.pennypulse.core.ai.memory.MemoryBook
import app.pennypulse.core.ai.memory.MemoryWork
import app.pennypulse.core.ai.memory.Reflector
import app.pennypulse.core.ai.memory.Summariser
import app.pennypulse.core.ai.models.DeviceState
import app.pennypulse.core.ai.models.ModelRouter
import app.pennypulse.core.ai.playbook.PlaybookLibrary
import app.pennypulse.core.ai.playbook.PlaybookRunner
import app.pennypulse.core.ai.playbook.SlotResolver
import app.pennypulse.core.ai.playbook.SnapshotSlotResolver
import app.pennypulse.core.ai.response.PipelineVoice
import app.pennypulse.core.ai.response.ResponsePipeline
import app.pennypulse.core.ai.response.SessionThread
import app.pennypulse.core.ai.response.VoiceSettings
import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.core.ai.workflow.WorkflowLibrary
import app.pennypulse.core.ai.workflow.WorkflowRunner
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.config.ConfigFeatureGate
import app.pennypulse.core.config.ConfigRepository
import app.pennypulse.core.entitlements.UsageTracker
import app.pennypulse.domain.affordability.AffordRulesSource
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.chat.ChatSessions
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.lock.AppLockState
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.ProposalOrigin
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.BudgetWarningLimits
import app.pennypulse.domain.voice.VoiceIntake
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
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.JsonObject

/** 32 hex characters: matches the server's `[A-Za-z0-9_-]{8,64}`. */
internal fun newRequestId(): String = UUID.randomUUID().toString().replace("-", "")

/** The harness that writes `voice` batches (P14 E). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class VoiceHarness

@Module
@InstallIn(SingletonComponent::class)
object AiCloudModule {
    @Provides @Singleton
    fun modelRouter(@ApplicationContext app: Context, config: ConfigRepository, gate: ConfigFeatureGate, lock: AppLockState, clock: Clock): ModelRouter {
        val power = app.getSystemService(android.os.PowerManager::class.java)
        val net = app.getSystemService(android.net.ConnectivityManager::class.java)
        return ModelRouter({
            val policy = config.now().payload.modelPolicy
            policy["default"].orEmpty() + policy[gate.agentBudgetTier()].orEmpty()
        }, {
            val hot = android.os.Build.VERSION.SDK_INT >= 29 && power.currentThermalStatus >= android.os.PowerManager.THERMAL_STATUS_SEVERE
            DeviceState(net.activeNetwork != null, lock.isLocked(), hot, power.isPowerSaveMode)
        }, clock)
    }

    @Provides @Singleton
    fun converse(
        auth: AuthSession,
        client: ServerClient,
        integrity: IntegrityTokenSource,
        usage: UsageTracker,
        clock: Clock,
        consent: CloudConsent,
        router: ModelRouter,
        gate: FeatureGate,
    ): AiConverse =
        AiConverse(auth, client, integrity, usage, clock, ::newRequestId, consent, router, gate)

    /** The cloud adapter; :app puts the local model in front of it (P13 part I, `LocalFirstUnderstanders`). */
    @Provides @Singleton
    fun cloudUnderstanders(
        converse: AiConverse,
        clock: Clock,
        version: AppVersion,
    ): CloudUnderstanderFactory = CloudUnderstanderFactory(converse, clock, version)

    // A Hilt provider: each parameter is one store the context reads; grouping them would only add a wrapper type.
    @Suppress("LongParameterList")
    @Provides
    @Singleton
    fun context(
        categories: CategoryReader,
        accounts: AccountReader,
        learned: LearnedPreferences,
        profile: ProfileReader,
        auth: AuthSession,
        periods: PeriodNavigator,
        records: RecordsReader,
        clock: Clock,
        workflows: WorkflowLibrary,
        home: HomeReader,
        afterLog: AfterLogPreferences,
        consent: CloudConsent,
        memory: MemoryStore,
    ): HarnessContext = PhoneContext(categories, accounts, learned, profile, auth, periods, records, clock, workflows, home, afterLog, consent, memory)

    /** The workflows from the signed config this app can run (P13 part F). */
    @Provides @Singleton
    fun workflows(config: ConfigRepository, catalog: ActionCatalog, version: AppVersion, playbooks: PlaybookLibrary): WorkflowLibrary =
        WorkflowLibrary(ConfigWorkflows(config), catalog, version.name, playbooks)

    /** The v2 playbooks from the signed config this app can run (P16a part D). Not asked for by the chat until the lane selector (part E). */
    @Provides @Singleton
    fun playbooks(config: ConfigRepository, tools: ToolCatalog, version: AppVersion): PlaybookLibrary =
        PlaybookLibrary(ConfigPlaybooks(config), tools, version.name)

    @Provides @Singleton
    fun slotResolver(snapshot: MoneySnapshot, profile: ProfileReader): SlotResolver = SnapshotSlotResolver(snapshot, profile)

    @Provides
    @Suppress("LongParameterList")
    fun playbookRunner(
        tools: ToolCatalog,
        selector: ToolsetSelector,
        loop: AgentLoop,
        desk: ProposalDesk,
        ids: IdGenerator,
        resolver: SlotResolver,
        periods: PeriodNavigator,
        texts: Texts,
        lock: AppLockState,
        dialogue: AffordDialogue,
        writer: AffordWriter,
        affordLog: AffordAdviceLog,
    ): PlaybookRunner = PlaybookRunner(tools, selector, loop, desk, ids, resolver, periods, texts, lock, dialogue, writer, affordLog)

    /** The affordability composer (LLD 24 N31): the answer brief of the layered report, worded by `compose` inside the guards. */
    @Provides @Singleton
    fun affordWriter(
        converse: AiConverse,
        version: AppVersion,
        config: ConfigRepository,
        thread: SessionThread,
    ): AffordWriter = AffordWriter(CloudComposer(converse, version), { VoiceSettings.from(config.now().payload.voice) }, thread)

    /** The affordability dialogue (LLD 24 stage E): the planner's asks, worded by the cloud when it can, by fixed templates when it cannot. */
    @Provides @Singleton
    fun affordDialogue(
        rules: AffordRulesSource,
        converse: AiConverse,
        version: AppVersion,
    ): AffordDialogue = AffordDialogue(rules, CloudAskComposer(converse, version))

    /** Penny's fixed lines from the content library, with the built-in lines as the last fallback. */
    @Provides @Singleton
    fun texts(content: ContentSource): Texts = Texts(ContentTemplates(content))

    @Provides @Singleton
    fun moneySnapshot(
        executor: ActionExecutor,
        ledger: LedgerReader,
        periods: PeriodNavigator,
        review: ReviewMarks,
        clock: Clock,
        lock: AppLockState,
    ): MoneySnapshot = MoneySnapshot(executor, ledger, periods, review, clock, lock)

    @Provides
    fun contextBuilder(config: ConfigRepository, warnings: BudgetWarningLimits): ContextBuilder = ContextBuilder(
        { plan -> ContextBudget.from(config.now().payload, plan) },
        { warnings.thresholds().firstOrNull { it in 1..99 } ?: BudgetWarningLimits.DEFAULT.first() },
    )

    @Provides
    fun runner(
        workflows: WorkflowLibrary,
        executor: ActionExecutor,
        catalog: ActionCatalog,
        periods: PeriodNavigator,
        gate: FeatureGate,
        texts: Texts,
        converse: AiConverse,
        version: AppVersion,
        snapshot: MoneySnapshot,
        config: ConfigRepository,
        thread: SessionThread,
    ): WorkflowRunner = WorkflowRunner(
        workflows,
        executor,
        catalog,
        periods,
        gate,
        texts,
        // Every explanation goes through the response pipeline (LLD 24 §21); the old CloudExplainer stays for servers without `compose`.
        ComposingExplainer(converse, version, { composer -> ResponsePipeline(composer) { VoiceSettings.from(config.now().payload.voice) } }, thread),
        snapshot,
    )

    /** The running record of the current chat (LLD 24 §21.6, AF28): one per app run, folded and masked by code. */
    @Provides @Singleton
    fun sessionThread(): SessionThread = SessionThread()

    @Provides @Singleton
    @Suppress("LongParameterList")
    fun loop(
        @ApplicationContext application: Context,
        catalog: ToolCatalog,
        actions: ActionCatalog,
        selector: ToolsetSelector,
        builder: ContextBuilder,
        converse: AiConverse,
        clock: Clock,
        lock: AppLockState,
        config: ConfigRepository,
        profiles: ProfileReader,
        gate: FeatureGate,
    ): AgentLoop = AgentLoop(
        catalog, selector, builder,
        AgentModel { id, body ->
            val access = gate.canUse(FeatureKeys.OPEN_LOOP)
            if (access != GateDecision.Allowed && access !is GateDecision.LimitReached) return@AgentModel null
            (converse.call(id, TurnCodec.PURPOSE, body, JsonObject(emptyMap())) as? ConverseResult.Answered)?.text
        },
        LedgerStore(application.noBackupFilesDir.resolve(app.pennypulse.domain.chat.ChatRules.AGENT_CHECKPOINT_DIRECTORY)), lock, clock,
        { tier -> LoopLimits.from(tier, config.now().payload) }, { actions.find(ActionName(it))?.spec?.kind == ActionKind.WRITE },
        { profiles.profile.first()?.monthlyIncomeMinor?.let(::Money) },
        PipelineVoice { VoiceSettings.from(config.now().payload.voice) },
    )

    @Provides
    @Suppress("LongParameterList")
    fun grouped(
        loop: AgentLoop,
        workflows: WorkflowLibrary,
        runner: WorkflowRunner,
        selector: ToolsetSelector,
        snapshot: MoneySnapshot,
        chats: ChatStore,
        gate: ConfigFeatureGate,
        clock: Clock,
        lock: AppLockState,
        auth: AuthSession,
        books: PlaybookLibrary,
        play: PlaybookRunner,
        converse: AiConverse,
        tools: ToolCatalog,
        memory: MemoryBook,
        choices: SpendChoiceDesk,
        sessions: ChatSessions,
    ) = GroupedQuestions(loop, workflows, runner, selector, snapshot, chats, {
        gate.agentBudgetTier()
    }, clock, lock, books, play, gate, converse::alreadyCounted, { (auth.state.value as? AuthState.SignedIn)?.sid }, tools, memory, choices, sessions::summary)

    /** One harness for the one chat; its conversation state lives as long as the app process (LLD 21 §9.3). */
    // A Hilt provider: each parameter is one collaborator the harness needs; a wrapper type would only move the list.
    @Suppress("LongParameterList")
    @Provides
    @Singleton
    fun harness(
        context: HarnessContext,
        understanders: UnderstanderFactory,
        gate: FeatureGate,
        ids: IdGenerator,
        desk: ProposalDesk,
        clock: Clock,
        workflows: WorkflowLibrary,
        runner: WorkflowRunner,
        texts: Texts,
        settings: SettingsDesk,
        entries: EntryDesk,
        local: LocalModelReady,
        grouped: GroupedQuestions,
        memory: MemoryBook,
        choices: SpendChoiceDesk,
    ): Harness = buildHarness(context, understanders, gate, ids, desk, clock, workflows, runner, texts, settings, entries, local, grouped, memory, choices)

    @Provides @Singleton
    fun spendChoiceDesk(executor: ActionExecutor, store: SpendChoiceStore, desk: ProposalDesk, ids: IdGenerator): SpendChoiceDesk =
        SpendChoiceDesk(executor, store, desk, ids::newId)

    /** When the chat's sessions start and end (LLD 22 §10.1). It drives the one chat harness, never the voice one. */
    @Provides @Singleton
    @Suppress("LongParameterList")
    fun chatSessionManager(
        harness: Harness,
        chats: ChatStore,
        sessions: ChatSessions,
        forms: ProposalService,
        clock: Clock,
        work: MemoryWork,
    ): ChatSessionManager =
        ChatSessionManager(harness, chats, sessions, forms, clock, onChatEnded = { work.kick() }, onExchange = { work.fold(it) })

    @Provides @Singleton
    fun memoryBook(store: MemoryStore, learned: LearnedPreferences): MemoryBook = MemoryBook(store, learned)

    @Provides @Singleton
    @Suppress("LongParameterList")
    fun adviceBook(store: MemoryStore, executor: ActionExecutor, ledger: LedgerReader, lock: AppLockState, clock: Clock, ids: IdGenerator): AdviceBook =
        AdviceBook(store, executor, ledger, lock, clock, ids)

    /**
     * Penny's background work: the summary of a long chat (§9.5) and the learning step at the end of one (§11.3). Neither is a use,
     * and each runs only where a cloud question would be allowed.
     */
    @Provides @Singleton
    @Suppress("LongParameterList")
    fun memoryWork(
        advice: AdviceBook,
        sessions: ChatSessions,
        store: MemoryStore,
        context: HarnessContext,
        converse: AiConverse,
        gate: FeatureGate,
        lock: AppLockState,
        clock: Clock,
        ids: IdGenerator,
        affordLog: AffordAdviceLog,
    ): MemoryWork {
        suspend fun background(purpose: String, body: JsonObject): String? {
            val access = gate.canUse(FeatureKeys.CLOUD_ALLOWANCE)
            if (access != GateDecision.Allowed && access !is GateDecision.LimitReached) return null
            // A fresh request id in the server's own form.
            return (converse.call(newRequestId(), purpose, body, JsonObject(emptyMap())) as? ConverseResult.Answered)?.text
        }
        val reflector = Reflector(sessions, store, context, { _, body -> background(REFLECT_PURPOSE, body) }, lock, clock, ids)
        val summariser = Summariser(sessions, context, { _, body -> background(SUMMARISE_PURPOSE, body) }, lock, ids)
        return MemoryWork(advice, reflector, CoroutineScope(SupervisorJob() + Dispatchers.Default), summariser, affordLog)
    }

    /**
     * A second harness for spoken entries from the logger and the Speak overlay (P14 E): same gates and the same understanding, but its
     * rows are `voice` batches (the review form's input) and its conversation is its own, so a voice entry never joins the chat's form.
     */
    @Suppress("LongParameterList")
    @Provides
    @Singleton
    @VoiceHarness
    fun voiceHarness(
        context: HarnessContext,
        understanders: UnderstanderFactory,
        gate: FeatureGate,
        ids: IdGenerator,
        intake: ProposalIntake,
        service: ProposalService,
        clock: Clock,
        workflows: WorkflowLibrary,
        runner: WorkflowRunner,
        texts: Texts,
        settings: SettingsDesk,
        entries: EntryDesk,
        local: LocalModelReady,
    ): Harness = buildHarness(
        context, understanders, gate, ids, ReviewDesk(intake, service, ProposalOrigin.VOICE), clock, workflows, runner, texts, settings, entries, local,
        handsQuestionsOver = true,
    )

    @Provides @Singleton
    fun voiceIntake(@VoiceHarness harness: Harness, lock: AppLockState): VoiceIntake = HarnessVoiceIntake(harness, lock)

    @Suppress("LongParameterList")
    private fun buildHarness(
        context: HarnessContext,
        understanders: UnderstanderFactory,
        gate: FeatureGate,
        ids: IdGenerator,
        desk: ProposalDesk,
        clock: Clock,
        workflows: WorkflowLibrary,
        runner: WorkflowRunner,
        texts: Texts,
        settings: SettingsDesk,
        entries: EntryDesk,
        local: LocalModelReady,
        grouped: GroupedQuestions? = null,
        memory: MemoryBook? = null,
        choices: SpendChoiceDesk? = null,
        handsQuestionsOver: Boolean = false,
    ): Harness = Harness(
        context = context,
        understanders = understanders,
        validator = UnderstandingValidator(workflows, gate),
        router = Router(ids),
        desk = desk,
        gate = gate,
        clock = clock,
        newRequestId = ::newRequestId,
        questions = runner,
        tasks = ChatTaskRunner(settings, desk, ids, texts, entries),
        texts = texts,
        local = local,
        grouped = grouped,
        memory = memory,
        choices = choices,
        handsQuestionsOver = handsQuestionsOver,
    )

    /** The chat's review form over the review service (LLD 07). */
    @Provides @Singleton
    fun proposalDesk(intake: ProposalIntake, service: ProposalService): ProposalDesk = ReviewDesk(intake, service)

    /** Saved entries for edit, delete and undo by chat (P13 part G, AI-U07). */
    @Provides @Singleton
    fun entryDesk(executor: ActionExecutor, lookup: TransactionLookup, service: ProposalService): EntryDesk = ActionEntryDesk(executor, lookup, service::undo)

    /** Settings by chat that apply at once with Undo (P13 part G). */
    @Provides @Singleton
    fun settingsDesk(settings: ChatSettings): SettingsDesk = ChatSettingsDesk(settings)
}
