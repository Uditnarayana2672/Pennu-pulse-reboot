package app.pennypulse.di

import app.pennypulse.core.config.ConfigRuleLimits
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.rules.RuleLimits
import app.pennypulse.domain.rules.RuleStatsReader
import app.pennypulse.domain.rules.RuleStatsRebuilder
import app.pennypulse.domain.rules.RuleStatsStore
import app.pennypulse.rules.MistakeCheck
import app.pennypulse.rules.PreSaveCheck
import app.pennypulse.rules.StatsUpdater
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Singleton

/**
 * The rule engines (LLD 06, step 4). :core:rules is pure Kotlin with no DI annotations (S4-C4, PP-D78), so its classes are
 * provided here, the same way ActionsModule provides the actions.
 */
@Module
@InstallIn(SingletonComponent::class)
object RulesModule {
    /** One bus for the whole app (LLD 03 §4). */
    @Provides @Singleton
    fun eventBus(): DomainEventBus = DomainEventBus()

    @Provides
    fun ruleLimits(impl: ConfigRuleLimits): RuleLimits = impl

    @Provides @Singleton
    fun statsUpdater(store: RuleStatsStore, bus: DomainEventBus, clock: Clock): StatsUpdater = StatsUpdater(store, bus, clock)

    @Provides
    fun statsRebuilder(updater: StatsUpdater): RuleStatsRebuilder = updater

    @Provides
    fun preSaveCheck(stats: RuleStatsReader, limits: RuleLimits): PreSaveCheck = MistakeCheck(stats, limits)
}
