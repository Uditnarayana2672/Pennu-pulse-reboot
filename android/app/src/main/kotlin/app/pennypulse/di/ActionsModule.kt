package app.pennypulse.di

import app.pennypulse.core.actions.Action
import app.pennypulse.core.actions.ActionCatalog
import app.pennypulse.core.actions.ActionExecutor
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
import app.pennypulse.core.actions.affordability.AffordAdviceLog
import app.pennypulse.core.actions.affordability.AffordCheckAction
import app.pennypulse.core.actions.affordability.AffordRunner
import app.pennypulse.core.actions.affordability.AffordScenarioAction
import app.pennypulse.core.actions.affordability.BehaviourHabits
import app.pennypulse.core.actions.affordability.CutPlanAction
import app.pennypulse.core.actions.affordability.EmiEnvelopeAction
import app.pennypulse.core.actions.affordability.OfferCheckAction
import app.pennypulse.core.actions.analysis.CategoryTrendAction
import app.pennypulse.core.actions.analysis.CompareMonthsAction
import app.pennypulse.core.actions.analysis.GetIncomeAction
import app.pennypulse.core.actions.analysis.GetSpendingAction
import app.pennypulse.core.actions.analysis.SavingsThisMonthAction
import app.pennypulse.core.actions.analysis.SpendingByAccountAction
import app.pennypulse.core.actions.analysis.SpendingByDayAction
import app.pennypulse.core.actions.analysis.TopCategoriesAction
import app.pennypulse.core.actions.behaviour.BehaviourLoader
import app.pennypulse.core.actions.behaviour.ConfirmLabelAction
import app.pennypulse.core.actions.behaviour.ConfirmLinkAction
import app.pennypulse.core.actions.behaviour.DiagnoseSpendingAction
import app.pennypulse.core.actions.behaviour.DismissFindingAction
import app.pennypulse.core.actions.behaviour.NetAnalysisReader
import app.pennypulse.core.actions.behaviour.NetLedgerReader
import app.pennypulse.core.actions.behaviour.OverrunStatusAction
import app.pennypulse.core.actions.behaviour.ProfileCache
import app.pennypulse.core.actions.behaviour.RemoveLinkAction
import app.pennypulse.core.actions.behaviour.SetSpendPreferenceAction
import app.pennypulse.core.actions.behaviour.SpendForecastAction
import app.pennypulse.core.actions.budget.BudgetBasisAction
import app.pennypulse.core.actions.budget.BudgetPaceAction
import app.pennypulse.core.actions.budget.CopyBudgetsFromLastMonthAction
import app.pennypulse.core.actions.budget.DaysLeftInPeriodAction
import app.pennypulse.core.actions.budget.GetBudgetStatusAction
import app.pennypulse.core.actions.budget.RecurringDetectorAction
import app.pennypulse.core.actions.budget.RemoveLimitAction
import app.pennypulse.core.actions.budget.SafeToSpendAction
import app.pennypulse.core.actions.budget.SetBudgetAction
import app.pennypulse.core.actions.budget.SetIncomeSplitAction
import app.pennypulse.core.actions.budget.SuggestLimitsAction
import app.pennypulse.core.actions.categories.ArchiveCategoryAction
import app.pennypulse.core.actions.categories.CreateCategoryAction
import app.pennypulse.core.actions.categories.DeleteCategoryAction
import app.pennypulse.core.actions.categories.ListCategoriesAction
import app.pennypulse.core.actions.categories.MergeCategoriesAction
import app.pennypulse.core.actions.categories.RenameCategoryAction
import app.pennypulse.core.actions.categories.RestoreCategoryAction
import app.pennypulse.core.actions.note.SyncDayNote
import app.pennypulse.core.actions.records.BiggestEntriesAction
import app.pennypulse.core.actions.records.DeleteTransactionAction
import app.pennypulse.core.actions.records.EditTransactionAction
import app.pennypulse.core.actions.records.GetEntryAction
import app.pennypulse.core.actions.records.LastEntriesAction
import app.pennypulse.core.actions.records.LogTransactionAction
import app.pennypulse.core.actions.records.LoggingGapsAction
import app.pennypulse.core.actions.records.QueryLedgerAction
import app.pennypulse.core.actions.records.SaveReview
import app.pennypulse.core.actions.records.SearchTransactionsAction
import app.pennypulse.core.actions.records.UnusualEntriesAction
import app.pennypulse.core.actions.review.ListLearnedAction
import app.pennypulse.core.actions.review.ListOpenProposalsAction
import app.pennypulse.core.actions.review.NoSpendDaysAction
import app.pennypulse.core.actions.review.StreakStatusAction
import app.pennypulse.core.actions.settings.ChangeSalaryDateAction
import app.pennypulse.core.actions.settings.DeleteAllDataAction
import app.pennypulse.core.actions.settings.ExportDataAction
import app.pennypulse.core.actions.settings.SetPreferenceAction
import app.pennypulse.core.actions.sms.LogBankSms
import app.pennypulse.core.config.ConfigFeatureGate
import app.pennypulse.domain.affordability.AffordFactsReader
import app.pennypulse.domain.affordability.AffordRulesSource
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.behaviour.BehaviourRulesSource
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.TxnLinkStore
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.localmodel.NoteReader
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.note.DayNotes
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.AccountWriter
import app.pennypulse.domain.port.AnalysisReader
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.BudgetWriter
import app.pennypulse.domain.port.DataEraser
import app.pennypulse.domain.port.DataExporter
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.ProfileWriter
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.port.SalaryDateChanger
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.port.TransactionDeleter
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.port.TransactionWriter
import app.pennypulse.domain.reminder.ReminderScheduler
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.CategoryWriter
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.review.ReviewFacts
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.review.SuspiciousAmount
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.PostLogHistory
import app.pennypulse.domain.rules.RuleLimits
import app.pennypulse.domain.rules.RuleStatsReader
import app.pennypulse.domain.sms.SmsLedger
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import java.time.Clock
import java.util.UUID
import javax.inject.Singleton

/**
 * The action registry (P8a, LLD 04). Actions join with @IntoSet as each screen moves behind ports (P8 parts A-G).
 * Writes from voice, chat, SMS and the agent go to the review list (step 5, ReviewModule).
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
        fun logTransaction(
            writer: TransactionWriter,
            facts: ReviewFacts,
            marks: ReviewMarks,
            writes: AtomicWrites,
            clock: Clock,
            messages: SmsLedger,
        ): Action<*, *> =
            LogTransactionAction(writer, SaveReview(facts, marks, writes, clock, messages))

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

        @Provides @IntoSet
        fun setPreference(
            profile: ProfileWriter,
            themes: ThemePreference,
            reminders: ReminderScheduler,
            afterLog: AfterLogPreferences,
            chat: ChatPreferences,
            consent: CloudConsent,
        ): Action<*, *> = SetPreferenceAction(profile, themes, reminders, afterLog, chat, consent)

        @Provides @IntoSet
        fun changeSalaryDate(salary: SalaryDateChanger): Action<*, *> = ChangeSalaryDateAction(salary)

        @Provides @IntoSet
        fun exportData(exporter: DataExporter): Action<*, *> = ExportDataAction(exporter)

        @Provides @IntoSet
        fun deleteAllData(eraser: DataEraser): Action<*, *> = DeleteAllDataAction(eraser)

        // Read actions for chat (P8 part G). No screen calls them.
        @Provides @IntoSet
        fun getSpending(analysis: AnalysisReader, links: TxnLinkStore): Action<*, *> = GetSpendingAction(NetAnalysisReader(analysis, links))

        @Provides @IntoSet
        fun getIncome(analysis: AnalysisReader, links: TxnLinkStore): Action<*, *> = GetIncomeAction(NetAnalysisReader(analysis, links))

        @Provides @IntoSet
        fun topCategories(analysis: AnalysisReader, links: TxnLinkStore): Action<*, *> = TopCategoriesAction(NetAnalysisReader(analysis, links))

        @Provides @IntoSet
        fun compareMonths(analysis: AnalysisReader, links: TxnLinkStore): Action<*, *> = CompareMonthsAction(NetAnalysisReader(analysis, links))

        @Provides @IntoSet
        fun savingsThisMonth(analysis: AnalysisReader, links: TxnLinkStore): Action<*, *> = SavingsThisMonthAction(NetAnalysisReader(analysis, links))

        @Provides @IntoSet
        fun searchTransactions(
            periods: PeriodNavigator,
            records: RecordsReader,
        ): Action<*, *> = SearchTransactionsAction(periods, records)

        // Reads for the starting workflows (P13 part F).
        @Provides @IntoSet
        fun budgetBasis(ledger: LedgerReader, board: BudgetBoardReader, periods: PeriodNavigator, profile: ProfileReader, clock: Clock): Action<*, *> =
            BudgetBasisAction(ledger, board, periods, profile, clock)

        @Provides @IntoSet
        fun suggestLimits(ledger: LedgerReader, board: BudgetBoardReader, periods: PeriodNavigator, profile: ProfileReader, clock: Clock): Action<*, *> =
            SuggestLimitsAction(ledger, board, periods, profile, clock)

        @Provides @IntoSet
        fun recurringDetector(ledger: LedgerReader, board: BudgetBoardReader, periods: PeriodNavigator, profile: ProfileReader, clock: Clock): Action<*, *> =
            RecurringDetectorAction(ledger, board, periods, profile, clock)

        @Provides @IntoSet
        fun queryLedger(reader: LedgerReader, links: TxnLinkStore): Action<*, *> = QueryLedgerAction(NetLedgerReader(reader, links))

        /** One profile cache for the engine's skills, stale after any action write (LLD 23 §5.1). Lazy: the executor holds the catalog. */
        @Provides @Singleton
        fun profileCache(executor: javax.inject.Provider<ActionExecutor>): ProfileCache = ProfileCache { executor.get().writeState.revision }

        @Provides
        fun behaviourLoader(
            ledger: LedgerReader,
            board: BudgetBoardReader,
            periods: PeriodNavigator,
            categories: CategoryReader,
            rules: BehaviourRulesSource,
            cache: ProfileCache,
            clock: Clock,
            choices: SpendChoiceStore,
            links: TxnLinkStore,
        ): BehaviourLoader = BehaviourLoader(ledger, board, periods, categories, rules, cache, clock, choices = choices, links = links)

        @Provides @IntoSet
        fun confirmLink(store: TxnLinkStore): Action<*, *> = ConfirmLinkAction(store)

        @Provides @IntoSet
        fun removeLink(store: TxnLinkStore): Action<*, *> = RemoveLinkAction(store)

        @Provides @IntoSet
        fun setSpendPreference(store: SpendChoiceStore): Action<*, *> = SetSpendPreferenceAction(store)

        @Provides @IntoSet
        fun confirmLabel(store: SpendChoiceStore): Action<*, *> = ConfirmLabelAction(store)

        @Provides @IntoSet
        fun dismissFinding(store: SpendChoiceStore): Action<*, *> = DismissFindingAction(store)

        @Provides @IntoSet
        fun diagnoseSpending(loader: BehaviourLoader): Action<*, *> = DiagnoseSpendingAction(loader)

        @Provides
        fun affordRunner(
            facts: AffordFactsReader,
            rules: AffordRulesSource,
            behaviour: BehaviourRulesSource,
            loader: BehaviourLoader,
            clock: Clock,
            log: AffordAdviceLog,
        ): AffordRunner = AffordRunner(facts, rules, behaviour, BehaviourHabits(loader), clock, log)

        @Provides
        @Singleton
        fun affordAdviceLog(
            store: MemoryStore,
            ledger: LedgerReader,
            clock: Clock,
        ): AffordAdviceLog = AffordAdviceLog(store, ledger, clock)

        @Provides @IntoSet
        fun affordCheck(runner: AffordRunner): Action<*, *> = AffordCheckAction(runner)

        @Provides @IntoSet
        fun affordScenario(runner: AffordRunner): Action<*, *> = AffordScenarioAction(runner)

        @Provides @IntoSet
        fun emiEnvelope(runner: AffordRunner): Action<*, *> = EmiEnvelopeAction(runner)

        @Provides @IntoSet
        fun offerCheck(runner: AffordRunner): Action<*, *> = OfferCheckAction(runner)

        @Provides @IntoSet
        fun cutPlan(runner: AffordRunner): Action<*, *> = CutPlanAction(runner)

        @Provides @IntoSet
        fun overrunStatus(loader: BehaviourLoader): Action<*, *> = OverrunStatusAction(loader)

        @Provides @IntoSet
        fun spendForecast(loader: BehaviourLoader): Action<*, *> = SpendForecastAction(loader)

        @Provides @IntoSet
        fun getEntry(reader: LedgerReader): Action<*, *> = GetEntryAction(reader)

        @Provides @IntoSet
        fun safeToSpend(home: HomeReader): Action<*, *> = SafeToSpendAction(home)

        @Provides @IntoSet
        fun daysLeftInPeriod(
            periods: PeriodNavigator,
            board: BudgetBoardReader,
            clock: Clock,
        ): Action<*, *> = DaysLeftInPeriodAction(periods, board, clock)

        @Provides @IntoSet
        fun spendingByAccount(analysis: AnalysisReader, links: TxnLinkStore): Action<*, *> = SpendingByAccountAction(NetAnalysisReader(analysis, links))

        @Provides @IntoSet
        fun spendingByDay(
            analysis: AnalysisReader,
            links: TxnLinkStore,
            clock: Clock,
        ): Action<*, *> = SpendingByDayAction(NetAnalysisReader(analysis, links), clock)

        @Provides @IntoSet
        fun categoryTrend(
            periods: PeriodNavigator,
            analysis: AnalysisReader,
            links: TxnLinkStore,
        ): Action<*, *> = CategoryTrendAction(periods, NetAnalysisReader(analysis, links))

        @Provides @IntoSet
        fun biggestEntries(
            periods: PeriodNavigator,
            records: RecordsReader,
        ): Action<*, *> = BiggestEntriesAction(periods, records)

        @Provides @IntoSet
        fun unusualEntries(
            periods: PeriodNavigator,
            records: RecordsReader,
            stats: RuleStatsReader,
            limits: RuleLimits,
        ): Action<*, *> = UnusualEntriesAction(periods, records, stats, limits)

        @Provides @IntoSet
        fun loggingGaps(
            periods: PeriodNavigator,
            records: RecordsReader,
            clock: Clock,
        ): Action<*, *> = LoggingGapsAction(periods, records, clock)

        @Provides @IntoSet
        fun lastEntries(
            periods: PeriodNavigator,
            records: RecordsReader,
        ): Action<*, *> = LastEntriesAction(periods, records)

        @Provides @IntoSet
        fun noSpendDays(
            periods: PeriodNavigator,
            records: RecordsReader,
            history: PostLogHistory,
            clock: Clock,
        ): Action<*, *> = NoSpendDaysAction(periods, records, history, clock)

        @Provides @IntoSet
        fun streakStatus(home: HomeReader): Action<*, *> = StreakStatusAction(home)

        @Provides @IntoSet
        fun listOpenProposals(store: ProposalStore): Action<*, *> = ListOpenProposalsAction(store)

        @Provides @IntoSet
        fun listLearned(
            learned: LearnedPreferences,
            categories: CategoryReader,
            accounts: AccountReader,
        ): Action<*, *> = ListLearnedAction(learned, categories, accounts)

        @Provides @Singleton
        fun gate(impl: ConfigFeatureGate): FeatureGate = impl

        @Provides @Singleton
        fun policy(gate: FeatureGate): PolicyEngine = PolicyEngine(gate)

        @Provides @Singleton
        fun logBankSms(
            actions: ActionExecutor,
            ledger: SmsLedger,
            accounts: AccountReader,
            categories: CategoryReader,
            reader: NoteReader,
            clock: Clock,
        ): LogBankSms = LogBankSms(actions, ledger, accounts, categories, reader, clock)

        /** One instance: its lock keeps two readings of a note from logging the same line twice. */
        @Provides @Singleton
        fun syncDayNote(
            notes: DayNotes,
            reader: NoteReader,
            actions: ActionExecutor,
            lookup: TransactionLookup,
            suspicious: SuspiciousAmount,
            writes: AtomicWrites,
            clock: Clock,
        ): SyncDayNote = SyncDayNote(notes, reader, actions, lookup, suspicious, writes, clock) { UUID.randomUUID().toString() }

        @Provides @Singleton
        fun executor(
            catalog: ActionCatalog,
            policy: PolicyEngine,
            reviewSink: ReviewSink,
        ): ActionExecutor = ActionExecutor(catalog, policy, reviewSink)
    }
}
