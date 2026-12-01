package app.pennypulse.di

import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ReviewSink
import app.pennypulse.core.actions.review.CategoryMaker
import app.pennypulse.core.actions.review.ChatSetup
import app.pennypulse.core.actions.review.ProposalIntake
import app.pennypulse.core.actions.review.ProposalService
import app.pennypulse.core.actions.settings.ChatSettings
import app.pennypulse.core.ai.models.AgentMetrics
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.allows
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.ChoiceProposal
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.review.ProposalValidator
import app.pennypulse.domain.review.ReviewFacts
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.SuspiciousAmount
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.rules.CheckContext
import app.pennypulse.rules.CheckDraft
import app.pennypulse.rules.CheckOutcome
import app.pennypulse.rules.PreSaveCheck
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** The review list (step 5, LLD 07): proposals come in through [ProposalIntake], the executor's review sink. */
@Module
@InstallIn(SingletonComponent::class)
object ReviewModule {
    /** The mistake check flags a proposed row only when the user would see it on a manual save too (gate + "After you log"). */
    @Provides
    fun suspiciousAmount(check: PreSaveCheck, facts: ReviewFacts, gate: FeatureGate, afterLog: AfterLogPreferences): SuspiciousAmount =
        SuspiciousAmount { amount, categoryId, note ->
            if (!gate.allows(FeatureKeys.MISTAKE_CHECK) || !afterLog.prefs.first().checkUnusualAmounts) return@SuspiciousAmount false
            val active = facts.categories().filter { !it.archived && !it.isIncome }.map { it.id }.toSet()
            check.check(CheckDraft(amount.minor, categoryId, note), CheckContext(active)) is CheckOutcome.Suggest
        }

    @Provides
    fun validator(facts: ReviewFacts, suspicious: SuspiciousAmount, clock: Clock): ProposalValidator = ProposalValidator(facts, suspicious, clock)

    @Provides @Singleton
    fun intake(store: ProposalStore, validator: ProposalValidator, ids: IdGenerator, clock: Clock): ProposalIntake =
        ProposalIntake(store, validator, ids, clock)

    @Provides @Singleton
    fun reviewSink(intake: ProposalIntake): ReviewSink = intake

    @Provides @Singleton
    @Suppress("LongParameterList")
    fun proposals(
        store: ProposalStore,
        validator: ProposalValidator,
        executor: ActionExecutor,
        atomic: AtomicWrites,
        marks: ReviewMarks,
        learned: LearnedPreferences,
        icons: IconCatalogRepository,
        settings: ChatSettings,
        setup: ChatSetup,
    ): ProposalService =
        ProposalService(store, validator, executor, atomic, marks, learned, icons, settings, setup) { row ->
            if (row is ChoiceProposal.Dismiss) AgentMetrics.record("dismissed.${row.detector}")
        }

    /** Saves the setup rows of a confirmed chat batch (P13 part G, AI-U06). */
    @Provides @Singleton
    fun chatSetup(executor: ActionExecutor, periods: PeriodNavigator, icons: IconCatalogRepository, clock: Clock): ChatSetup =
        ChatSetup(executor, periods, CategoryMaker(executor, icons), clock)

    /** Settings by chat (P13 part G): applied at once with Undo, or saved from a confirm card. */
    @Provides @Singleton
    fun chatSettings(
        executor: ActionExecutor,
        themes: ThemePreference,
        afterLog: AfterLogPreferences,
        chat: ChatPreferences,
        profile: ProfileReader,
        ids: IdGenerator,
    ): ChatSettings = ChatSettings(executor, themes, afterLog, chat, profile, ids::newId)
}
