package app.pennypulse.di

import app.pennypulse.core.config.ConfigRuleLimits
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.rules.BudgetWarningLimits
import app.pennypulse.domain.rules.PostLogReader
import app.pennypulse.domain.rules.RuleLimits
import app.pennypulse.domain.rules.RuleStatsReader
import app.pennypulse.domain.rules.RuleStatsRebuilder
import app.pennypulse.domain.rules.RuleStatsStore
import app.pennypulse.domain.rules.ThresholdMemory
import app.pennypulse.rules.BudgetThresholdRule
import app.pennypulse.rules.MistakeCheck
import app.pennypulse.rules.PostLogCoordinator
import app.pennypulse.rules.PostLogResults
import app.pennypulse.rules.PostLogRule
import app.pennypulse.rules.PostLogSlot
import app.pennypulse.rules.PreSaveCheck
import app.pennypulse.rules.SessionTracker
import app.pennypulse.rules.StatsUpdater
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import java.time.Clock
import javax.inject.Singleton

/**
 * The rule engines (LLD 06, step 4). :core:rules is pure Kotlin with no DI annotations (S4-C4, PP-D78), so its classes are
 * provided here, the same way ActionsModule provides the actions. A new post-log rule is one more `@Provides @IntoSet` below;
 * the slot orders the set by priority, so nothing else changes.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RulesModule {
    @Multibinds
    abstract fun postLogRules(): Set<@JvmSuppressWildcards PostLogRule>

    companion object {
        /** One bus for the whole app (LLD 03 §4). */
        @Provides @Singleton
        fun eventBus(): DomainEventBus = DomainEventBus()

        @Provides
        fun ruleLimits(impl: ConfigRuleLimits): RuleLimits = impl

        @Provides
        fun budgetWarningLimits(impl: ConfigRuleLimits): BudgetWarningLimits = impl

        @Provides @Singleton
        fun statsUpdater(store: RuleStatsStore, bus: DomainEventBus, clock: Clock): StatsUpdater = StatsUpdater(store, bus, clock)

        @Provides
        fun statsRebuilder(updater: StatsUpdater): RuleStatsRebuilder = updater

        @Provides
        fun preSaveCheck(stats: RuleStatsReader, limits: RuleLimits): PreSaveCheck = MistakeCheck(stats, limits)

        @Provides @Singleton
        fun sessions(clock: Clock): SessionTracker = SessionTracker(clock)

        @Provides @Singleton
        fun postLogSlot(rules: Set<@JvmSuppressWildcards PostLogRule>, gate: FeatureGate, sessions: SessionTracker, clock: Clock): PostLogSlot =
            PostLogSlot(rules, gate, sessions, clock)

        @Provides @Singleton
        fun postLogCoordinator(slot: PostLogSlot, bus: DomainEventBus): PostLogCoordinator = PostLogCoordinator(slot, bus)

        @Provides
        fun postLogResults(coordinator: PostLogCoordinator): PostLogResults = coordinator

        // Post-log rules, in the order the slot tries them: budget warning (10) first (S4-C2).
        @Provides @IntoSet
        fun budgetThresholdRule(reader: PostLogReader, memory: ThresholdMemory, limits: BudgetWarningLimits, clock: Clock): PostLogRule =
            BudgetThresholdRule(reader, memory, limits, clock)
    }
}
