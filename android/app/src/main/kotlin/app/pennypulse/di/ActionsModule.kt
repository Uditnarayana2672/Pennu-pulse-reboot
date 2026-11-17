package app.pennypulse.di

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionCatalog
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.ReviewSink
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.port.TransactionDeleter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import javax.inject.Singleton

/**
 * The action registry frame (P8a, LLD 04). Actions join with @IntoSet from later prompts; the set is empty today
 * and nothing calls the executor yet. Everything is allowed until gating arrives in step 3, and review in step 5.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ActionsModule {
    @Multibinds
    abstract fun actions(): Set<@JvmSuppressWildcards Action<*, *>>

    companion object {
        @Provides @Singleton
        fun catalog(actions: Set<@JvmSuppressWildcards Action<*, *>>): ActionCatalog = SetActionCatalog(actions)

        // Actions (LLD 04 §5). :core:actions has no DI annotations (P8-C2), so each one is provided here.
        @Provides @IntoSet
        fun deleteTransaction(deleter: TransactionDeleter): Action<*, *> = DeleteTransactionAction(deleter)

        @Provides @Singleton
        fun gate(): FeatureGate = FeatureGate { true }

        @Provides @Singleton
        fun reviewSink(): ReviewSink = NoReviewSink

        @Provides @Singleton
        fun policy(gate: FeatureGate): PolicyEngine = PolicyEngine(gate)

        @Provides @Singleton
        fun executor(
            catalog: ActionCatalog,
            policy: PolicyEngine,
            reviewSink: ReviewSink,
        ): ActionExecutor = ActionExecutor(catalog, policy, reviewSink)
    }
}
