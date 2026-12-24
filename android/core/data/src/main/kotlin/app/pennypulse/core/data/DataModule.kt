package app.pennypulse.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import app.pennypulse.core.data.accounts.AccountRepository
import app.pennypulse.core.data.affordability.RoomAffordFactsReader
import app.pennypulse.core.data.analysis.AnalysisRepository
import app.pennypulse.core.data.budget.BudgetRepository
import app.pennypulse.core.data.budget.HomeRepository
import app.pennypulse.core.data.budget.LedgerRepository
import app.pennypulse.core.data.budget.RecordsRepository
import app.pennypulse.core.data.budget.StreakService
import app.pennypulse.core.data.budget.TransactionRepository
import app.pennypulse.core.data.chat.ChatLookStore
import app.pennypulse.core.data.chat.CloudConsentStore
import app.pennypulse.core.data.chat.RoomChatStore
import app.pennypulse.core.data.choices.RoomSpendChoiceStore
import app.pennypulse.core.data.choices.RoomTxnLinkStore
import app.pennypulse.core.data.debt.RoomDebtStore
import app.pennypulse.core.data.export.DataExporter
import app.pennypulse.core.data.memory.RoomMemoryStore
import app.pennypulse.core.data.note.RoomDayNotes
import app.pennypulse.core.data.review.RoomAtomicWrites
import app.pennypulse.core.data.review.RoomLearnedPreferences
import app.pennypulse.core.data.review.RoomProposalStore
import app.pennypulse.core.data.review.RoomReviewFacts
import app.pennypulse.core.data.review.RoomReviewMarks
import app.pennypulse.core.data.rules.AfterLogStore
import app.pennypulse.core.data.rules.ContentHistoryRepository
import app.pennypulse.core.data.rules.PostLogHistoryRepository
import app.pennypulse.core.data.rules.PostLogRepository
import app.pennypulse.core.data.rules.RuleStatsRepository
import app.pennypulse.core.data.settings.SalaryDateService
import app.pennypulse.core.data.settings.SettingsRepository
import app.pennypulse.core.data.sms.RoomSmsLedger
import app.pennypulse.domain.affordability.AffordFactsReader
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.behaviour.SpendChoiceStore
import app.pennypulse.domain.behaviour.TxnLinkStore
import app.pennypulse.domain.chat.ChatPreferences
import app.pennypulse.domain.chat.ChatSessions
import app.pennypulse.domain.chat.ChatStore
import app.pennypulse.domain.content.ContentHistory
import app.pennypulse.domain.debt.DebtStore
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.note.DayNotes
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.AccountWriter
import app.pennypulse.domain.port.AnalysisReader
import app.pennypulse.domain.port.BudgetBoardReader
import app.pennypulse.domain.port.BudgetWriter
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.port.LedgerReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.ProfileWriter
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.port.SalaryDateChanger
import app.pennypulse.domain.port.StreakKeeper
import app.pennypulse.domain.port.ThemePreference
import app.pennypulse.domain.port.TransactionDeleter
import app.pennypulse.domain.port.TransactionLookup
import app.pennypulse.domain.port.TransactionWriter
import app.pennypulse.domain.repo.AppLockRepository
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.repo.CategoryWriter
import app.pennypulse.domain.repo.IconCatalogRepository
import app.pennypulse.domain.repo.IdGenerator
import app.pennypulse.domain.repo.OnboardingRepository
import app.pennypulse.domain.review.AtomicWrites
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.ProposalStore
import app.pennypulse.domain.review.ReviewFacts
import app.pennypulse.domain.review.ReviewMarks
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.PostLogHistory
import app.pennypulse.domain.rules.PostLogReader
import app.pennypulse.domain.rules.RuleStatsReader
import app.pennypulse.domain.rules.RuleStatsStore
import app.pennypulse.domain.rules.ThresholdMemory
import app.pennypulse.domain.sms.SmsLedger
import dagger.Binds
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

/** The running build's version code, compared with `icon_pack.min_app_build`. Provided by :app. */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class AppBuild

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {
    // Categories are bound as reader and writer only, so a screen can read but every write goes through an action (P8 part E).
    @Binds abstract fun categoryReader(impl: RoomCategoryRepository): CategoryReader

    @Binds abstract fun categoryWriter(impl: RoomCategoryRepository): CategoryWriter

    @Binds abstract fun onboarding(impl: RoomOnboardingRepository): OnboardingRepository

    @Binds abstract fun icons(impl: RoomIconCatalogRepository): IconCatalogRepository

    // Phase 2 ports (P8): the existing repositories implement them (S1-C4).
    @Binds abstract fun ledger(impl: LedgerRepository): LedgerReader

    @Binds abstract fun periods(impl: BudgetRepository): PeriodNavigator

    @Binds abstract fun records(impl: RecordsRepository): RecordsReader

    @Binds abstract fun deleter(impl: TransactionRepository): TransactionDeleter

    @Binds abstract fun writer(impl: TransactionRepository): TransactionWriter

    @Binds abstract fun lookup(impl: TransactionRepository): TransactionLookup

    @Binds abstract fun dayNotes(impl: RoomDayNotes): DayNotes

    @Binds abstract fun accounts(impl: AccountRepository): AccountReader

    @Binds abstract fun accountWriter(impl: AccountRepository): AccountWriter

    @Binds abstract fun board(impl: BudgetRepository): BudgetBoardReader

    @Binds abstract fun budgetWriter(impl: BudgetRepository): BudgetWriter

    @Binds abstract fun home(impl: HomeRepository): HomeReader

    @Binds abstract fun streaks(impl: StreakService): StreakKeeper

    @Binds abstract fun analysis(impl: AnalysisRepository): AnalysisReader

    @Binds abstract fun profileReader(impl: SettingsRepository): ProfileReader

    @Binds abstract fun profileWriter(impl: SettingsRepository): ProfileWriter

    @Binds abstract fun themes(impl: ThemeStore): ThemePreference

    @Binds abstract fun salaryDate(impl: SalaryDateService): SalaryDateChanger

    @Binds abstract fun exporter(impl: DataExporter): app.pennypulse.domain.port.DataExporter

    // Step 4 (P10): the rule engines' history, read by the mistake check and kept up to date by the stats updater.
    @Binds abstract fun ruleStatsReader(impl: RuleStatsRepository): RuleStatsReader

    @Binds abstract fun ruleStatsStore(impl: RuleStatsRepository): RuleStatsStore

    @Binds abstract fun afterLog(impl: AfterLogStore): AfterLogPreferences

    @Binds abstract fun postLogReader(impl: PostLogRepository): PostLogReader

    @Binds abstract fun thresholdMemory(impl: PostLogRepository): ThresholdMemory

    @Binds abstract fun postLogHistory(impl: PostLogHistoryRepository): PostLogHistory

    @Binds abstract fun contentHistory(impl: ContentHistoryRepository): ContentHistory

    // Step 5: the review list (LLD 07).
    @Binds abstract fun proposals(impl: RoomProposalStore): ProposalStore

    @Binds abstract fun learned(impl: RoomLearnedPreferences): LearnedPreferences

    @Binds abstract fun reviewMarks(impl: RoomReviewMarks): ReviewMarks

    @Binds abstract fun smsLedger(impl: RoomSmsLedger): SmsLedger

    // P16b part I: what Penny has learned (LLD 22 §11).
    @Binds abstract fun memory(impl: RoomMemoryStore): MemoryStore

    // P17 part G: the user's spending choices (LLD 23 §7, §10).
    @Binds abstract fun spendChoices(impl: RoomSpendChoiceStore): SpendChoiceStore

    // P17 part H: money that came back for a payment (LLD 23 §4.4).
    @Binds abstract fun txnLinks(impl: RoomTxnLinkStore): TxnLinkStore

    // P18: the schedules of Debt categories (DT-C2).
    @Binds abstract fun debtStore(impl: RoomDebtStore): DebtStore

    @Binds abstract fun affordFacts(impl: RoomAffordFactsReader): AffordFactsReader

    @Binds abstract fun atomicWrites(impl: RoomAtomicWrites): AtomicWrites

    @Binds abstract fun reviewFacts(impl: RoomReviewFacts): ReviewFacts

    // Step 5: the chat history in chat.db and how the chat looks (LLD 11).
    @Binds abstract fun chatStore(impl: RoomChatStore): ChatStore

    @Binds abstract fun chatSessions(impl: RoomChatStore): ChatSessions

    @Binds abstract fun chatLook(impl: ChatLookStore): ChatPreferences

    @Binds abstract fun cloudConsent(impl: CloudConsentStore): CloudConsent
}

@Module
@InstallIn(SingletonComponent::class)
object DataProviders {
    @Provides
    fun ids(): IdGenerator = IdGenerator { UUID.randomUUID().toString() }

    @Provides @Singleton
    fun appLockDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
            context.preferencesDataStoreFile("app_lock")
        }

    @Provides @Singleton @ThemeDataStore
    fun themeDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
            context.preferencesDataStoreFile("theme")
        }

    @Provides @Singleton
    fun appLock(store: DataStore<Preferences>, clock: Clock): AppLockRepository = PreferencesAppLockRepository(store, clock)
}
