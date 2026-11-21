package app.pennypulse.core.aicloud

import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.ai.harness.Harness
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.harness.ReviewDesk
import app.pennypulse.core.ai.harness.Router
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.harness.UnderstandingValidator
import app.pennypulse.core.ai.harness.WorkflowCatalog
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.IntegrityTokenSource
import app.pennypulse.core.auth.ServerClient
import app.pennypulse.core.entitlements.UsageTracker
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.review.LearnedPreferences
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.util.UUID
import javax.inject.Singleton

/** 32 hex characters: matches the server's `[A-Za-z0-9_-]{8,64}`. */
internal fun newRequestId(): String = UUID.randomUUID().toString().replace("-", "")

@Module
@InstallIn(SingletonComponent::class)
object AiCloudModule {
    @Provides @Singleton
    fun converse(auth: AuthSession, client: ServerClient, integrity: IntegrityTokenSource, usage: UsageTracker, clock: Clock): AiConverse =
        AiConverse(auth, client, integrity, usage, clock, ::newRequestId)

    @Provides @Singleton
    fun understanders(converse: AiConverse, clock: Clock, version: AppVersion): UnderstanderFactory = CloudUnderstanderFactory(converse, clock, version)

    @Provides @Singleton
    fun context(
        categories: CategoryReader,
        accounts: AccountReader,
        learned: LearnedPreferences,
        profile: ProfileReader,
        auth: AuthSession,
        periods: PeriodNavigator,
        records: RecordsReader,
        clock: Clock,
    ): HarnessContext = PhoneContext(categories, accounts, learned, profile, auth, periods, records, clock)

    /** One harness for the one chat; its conversation state lives as long as the app process (LLD 21 §9.3). */
    @Provides @Singleton
    fun harness(
        context: HarnessContext,
        understanders: UnderstanderFactory,
        gate: FeatureGate,
        ids: IdGenerator,
        intake: ProposalIntake,
        service: ProposalService,
        clock: Clock,
    ): Harness =
        Harness(
            context = context,
            understanders = understanders,
            validator = UnderstandingValidator(WorkflowCatalog.NONE, gate),
            router = Router(ids),
            desk = ReviewDesk(intake, service),
            gate = gate,
            clock = clock,
            newRequestId = ::newRequestId,
        )
}
