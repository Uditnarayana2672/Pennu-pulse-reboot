package app.pennypulse.core.aicloud

import app.pennypulse.core.actions.ActionCatalog
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.actions.settings.ChatSettings
import app.pennypulse.core.ai.context.ContextBudget
import app.pennypulse.core.ai.context.ContextBuilder
import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.core.ai.harness.ActionEntryDesk
import app.pennypulse.core.ai.harness.ChatSettingsDesk
import app.pennypulse.core.ai.harness.ChatTaskRunner
import app.pennypulse.core.ai.harness.ContentTemplates
import app.pennypulse.core.ai.harness.EntryDesk
import app.pennypulse.core.ai.harness.Harness
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.harness.HarnessVoiceIntake
import app.pennypulse.core.ai.harness.LocalModelReady
import app.pennypulse.core.ai.harness.ProposalDesk
import app.pennypulse.core.ai.harness.ReviewDesk
import app.pennypulse.core.ai.harness.Router
import app.pennypulse.core.ai.harness.SettingsDesk
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.harness.UnderstandingValidator
import app.pennypulse.core.ai.workflow.WorkflowLibrary
import app.pennypulse.core.ai.workflow.WorkflowRunner
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.config.ConfigRepository
import app.pennypulse.core.entitlements.UsageTracker
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.lock.AppLockState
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
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.util.UUID
import javax.inject.Qualifier
import javax.inject.Singleton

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
    fun converse(
        auth: AuthSession,
        client: ServerClient,
        integrity: IntegrityTokenSource,
        usage: UsageTracker,
        clock: Clock,
        consent: CloudConsent,
    ): AiConverse =
        AiConverse(auth, client, integrity, usage, clock, ::newRequestId, consent)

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
    ): HarnessContext = PhoneContext(categories, accounts, learned, profile, auth, periods, records, clock, workflows, home, afterLog, consent)

    /** The workflows from the signed config this app can run (P13 part F). */
    @Provides @Singleton
    fun workflows(config: ConfigRepository, catalog: ActionCatalog, version: AppVersion): WorkflowLibrary =
        WorkflowLibrary(ConfigWorkflows(config), catalog, version.name)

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
    ): WorkflowRunner = WorkflowRunner(workflows, executor, catalog, periods, gate, texts, CloudExplainer(converse, version, texts), snapshot)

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
    ): Harness = buildHarness(context, understanders, gate, ids, desk, clock, workflows, runner, texts, settings, entries, local)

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
