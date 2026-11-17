package app.pennypulse.di

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionCatalog
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.NoReviewSink
import app.pennypulse.core.actions.PolicyEngine
import app.pennypulse.core.actions.ReviewSink
import app.pennypulse.core.actions.SetActionCatalog
import app.pennypulse.core.actions.accounts.ArchiveAccountAction
import app.pennypulse.core.actions.accounts.CreateAccountAction
import app.pennypulse.core.actions.accounts.DeleteAccountAction
import app.pennypulse.core.actions.accounts.GetBalanceAction
import app.pennypulse.core.actions.accounts.ListAccountsAction
import app.pennypulse.core.actions.accounts.RestoreAccountAction
import app.pennypulse.core.actions.accounts.UpdateAccountAction
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.CopyBudgetsFromLastMonthAction
import app.pennypulse.core.actions.budget.GetBudgetStatusAction
import app.pennypulse.core.actions.budget.RemoveLimitAction
import app.pennypulse.core.actions.budget.SetBudgetAction
import app.pennypulse.core.actions.budget.SetIncomeSplitAction
import app.pennypulse.core.actions.categories.ArchiveCategoryAction
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.categories.DeleteCategoryAction
import app.pennypulse.core.actions.categories.ListCategoriesAction
import app.pennypulse.core.actions.categories.MergeCategoriesAction
import app.pennypulse.core.actions.categories.RenameCategoryAction
import app.pennypulse.core.actions.categories.RestoreCategoryAction
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.AccountWriter
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.BudgetWriter
import app.pennypulse.domain.port.TransactionDeleter
import app.pennypulse.domain.port.TransactionWriter
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.CategoryWriter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import javax.inject.Singleton

/**
 * The action registry (P8a, LLD 04). Actions join with @IntoSet as each screen moves behind ports (P8 parts A-G).
 * Everything is allowed until gating arrives in step 3, and review in step 5.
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

        @Provides @IntoSet
        fun logTransaction(writer: TransactionWriter): Action<*, *> = LogTransactionAction(writer)

        @Provides @IntoSet
        fun editTransaction(writer: TransactionWriter): Action<*, *> = EditTransactionAction(writer)

        @Provides @IntoSet
        fun setBudget(writer: BudgetWriter): Action<*, *> = SetBudgetAction(writer)

        @Provides @IntoSet
        fun removeLimit(writer: BudgetWriter): Action<*, *> = RemoveLimitAction(writer)

        @Provides @IntoSet
        fun copyBudgets(writer: BudgetWriter): Action<*, *> = CopyBudgetsFromLastMonthAction(writer)

        @Provides @IntoSet
        fun setIncomeSplit(writer: BudgetWriter): Action<*, *> = SetIncomeSplitAction(writer)

        @Provides @IntoSet
        fun getBudgetStatus(reader: BudgetBoardReader): Action<*, *> = GetBudgetStatusAction(reader)

        @Provides @IntoSet
        fun budgetPace(reader: BudgetBoardReader): Action<*, *> = BudgetPaceAction(reader)

        @Provides @IntoSet
        fun createAccount(writer: AccountWriter): Action<*, *> = CreateAccountAction(writer)

        @Provides @IntoSet
        fun updateAccount(writer: AccountWriter): Action<*, *> = UpdateAccountAction(writer)

        @Provides @IntoSet
        fun archiveAccount(writer: AccountWriter): Action<*, *> = ArchiveAccountAction(writer)

        @Provides @IntoSet
        fun restoreAccount(writer: AccountWriter): Action<*, *> = RestoreAccountAction(writer)

        @Provides @IntoSet
        fun deleteAccount(writer: AccountWriter): Action<*, *> = DeleteAccountAction(writer)

        @Provides @IntoSet
        fun listAccounts(reader: AccountReader): Action<*, *> = ListAccountsAction(reader)

        @Provides @IntoSet
        fun getBalance(reader: AccountReader): Action<*, *> = GetBalanceAction(reader)

        @Provides @IntoSet
        fun createCategory(writer: CategoryWriter): Action<*, *> = CreateCategoryAction(writer)

        @Provides @IntoSet
        fun renameCategory(writer: CategoryWriter): Action<*, *> = RenameCategoryAction(writer)

        @Provides @IntoSet
        fun archiveCategory(writer: CategoryWriter): Action<*, *> = ArchiveCategoryAction(writer)

        @Provides @IntoSet
        fun restoreCategory(writer: CategoryWriter): Action<*, *> = RestoreCategoryAction(writer)

        @Provides @IntoSet
        fun deleteCategory(writer: CategoryWriter): Action<*, *> = DeleteCategoryAction(writer)

        @Provides @IntoSet
        fun mergeCategories(writer: CategoryWriter): Action<*, *> = MergeCategoriesAction(writer)

        @Provides @IntoSet
        fun listCategories(reader: CategoryReader): Action<*, *> = ListCategoriesAction(reader)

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
