package app.pennypulse.di

import app.pennypulse.core.config.ConfigRuleLimits
import app.pennypulse.domain.content.ContentHistory
import app.pennypulse.domain.content.ContentLanguage
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.event.DomainEventBus
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.BudgetWarningLimits
import app.pennypulse.domain.rules.PostLogHistory
import app.pennypulse.domain.rules.PostLogLimits
import app.pennypulse.domain.rules.PostLogReader
import app.pennypulse.domain.rules.RuleLimits
import app.pennypulse.domain.rules.RuleStatsReader
import app.pennypulse.domain.rules.RuleStatsRebuilder
import app.pennypulse.domain.rules.RuleStatsStore
import app.pennypulse.domain.rules.ThresholdMemory
import app.pennypulse.rules.BudgetThresholdRule
import app.pennypulse.rules.FirstsInsight
import app.pennypulse.rules.InsightRule
import app.pennypulse.rules.InsightSource
import app.pennypulse.rules.LastMonthInsight
import app.pennypulse.rules.MistakeCheck
import app.pennypulse.rules.NoSpendInsight
import app.pennypulse.rules.PaceInsight
import app.pennypulse.rules.PostLogCoordinator
import app.pennypulse.rules.PostLogResults
import app.pennypulse.rules.PostLogRule
import app.pennypulse.rules.PostLogSlot
import app.pennypulse.rules.PreSaveCheck
import app.pennypulse.rules.RepetitionInsight
import app.pennypulse.rules.SessionTracker
import app.pennypulse.rules.SpecificQuoteRule
import app.pennypulse.rules.StatsUpdater
import app.pennypulse.rules.StreakInsight
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import java.time.Clock
import java.util.Locale
import javax.inject.Singleton

/**
 * The rule engines (LLD 06, step 4). :core:rules is pure Kotlin with no DI annotations (S4-C4, PP-D78), so its classes are
 * provided here, the same way ActionsModule provides the actions. A new post-log rule or insight is one more `@Provides @IntoSet`
 * below; the slot orders the rules by priority and the insight rule picks by score, so nothing else changes.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RulesModule {
    @Multibinds
    abstract fun postLogRules(): Set<@JvmSuppressWildcards PostLogRule>

    @Multibinds
    abstract fun insightSources(): Set<@JvmSuppressWildcards InsightSource>

    companion object {
        /** One bus for the whole app (LLD 03 §4). */
        @Provides @Singleton
        fun eventBus(): DomainEventBus = DomainEventBus()

        @Provides
        fun ruleLimits(impl: ConfigRuleLimits): RuleLimits = impl

        @Provides
        fun budgetWarningLimits(impl: ConfigRuleLimits): BudgetWarningLimits = impl

        @Provides
        fun postLogLimits(impl: ConfigRuleLimits): PostLogLimits = impl

        /** The device language; the content library prefers it and falls back to English (LLD 18 §2). */
        @Provides
        fun contentLanguage(): ContentLanguage = ContentLanguage { Locale.getDefault().language.ifBlank { "en" } }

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

        // Post-log rules, in the order the slot tries them: budget warning (10), specific quote (20), insight (30) (S4-C2).
        @Provides @IntoSet
        fun budgetThresholdRule(reader: PostLogReader, memory: ThresholdMemory, limits: BudgetWarningLimits, clock: Clock): PostLogRule =
            BudgetThresholdRule(reader, memory, limits, clock)

        @Provides @IntoSet
        fun specificQuoteRule(
            prefs: AfterLogPreferences,
            limits: PostLogLimits,
            warnings: BudgetWarningLimits,
            content: ContentSource,
            language: ContentLanguage,
            shown: ContentHistory,
            history: PostLogHistory,
            stats: RuleStatsReader,
            reader: PostLogReader,
            sessions: SessionTracker,
            clock: Clock,
        ): PostLogRule = SpecificQuoteRule(prefs, limits, warnings, content, language, shown, history, stats, reader, sessions, clock)

        @Provides @IntoSet
        fun insightRule(
            prefs: AfterLogPreferences,
            sources: Set<@JvmSuppressWildcards InsightSource>,
            content: ContentSource,
            language: ContentLanguage,
        ): PostLogRule = InsightRule(prefs, sources, content, language)

        // The insights, each its own class with its own usefulness score (Post-Log Insights.md).
        @Provides @IntoSet
        fun paceInsight(reader: PostLogReader, history: PostLogHistory, limits: PostLogLimits): InsightSource = PaceInsight(reader, history, limits)

        @Provides @IntoSet
        fun lastMonthInsight(history: PostLogHistory, limits: PostLogLimits): InsightSource = LastMonthInsight(history, limits)

        @Provides @IntoSet
        fun repetitionInsight(history: PostLogHistory, limits: PostLogLimits): InsightSource = RepetitionInsight(history, limits)

        @Provides @IntoSet
        fun streakInsight(history: PostLogHistory, limits: PostLogLimits): InsightSource = StreakInsight(history, limits)

        @Provides @IntoSet
        fun firstsInsight(history: PostLogHistory, limits: PostLogLimits): InsightSource = FirstsInsight(history, limits)

        @Provides @IntoSet
        fun noSpendInsight(history: PostLogHistory, limits: PostLogLimits): InsightSource = NoSpendInsight(history, limits)
    }
}
