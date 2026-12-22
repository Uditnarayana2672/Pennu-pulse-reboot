package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.harness.CloudReadiness
import app.pennypulse.core.ai.harness.ContextSnapshot
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.harness.ProfileCard
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.workflow.WorkflowLibrary
import app.pennypulse.core.auth.AuthSession
import app.pennypulse.core.auth.AuthState
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.CloudConsent
import app.pennypulse.domain.ai.EntryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.memory.MemoryKind
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.memory.MemoryStatus
import app.pennypulse.domain.memory.MemoryStore
import app.pennypulse.domain.model.Category
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.port.AccountReader
import app.pennypulse.domain.port.HomeReader
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.ProfileReader
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.repo.CategoryReader
import app.pennypulse.domain.review.LearnedPreferences
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.QuoteMode
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * [HarnessContext] from the phone's own stores (LLD 21 §4), read fresh for each message. Only this phone's data; the privacy floor
 * shapes it before anything leaves. Learned account words are treated as the account's aliases, so they are masked like its name.
 * Language is English until the language setting exists (LLD 21 §7.4 "new key"); the workflows are the runnable ones from config.
 */
class PhoneContext(
    private val categories: CategoryReader,
    private val accounts: AccountReader,
    private val learned: LearnedPreferences,
    private val profile: ProfileReader,
    private val auth: AuthSession,
    private val periods: PeriodNavigator,
    private val records: RecordsReader,
    private val clock: Clock,
    private val workflows: WorkflowLibrary,
    private val home: HomeReader,
    private val afterLog: AfterLogPreferences,
    private val consent: CloudConsent? = null,
    private val memory: MemoryStore? = null,
) : HarnessContext {
    override suspend fun snapshot(): ContextSnapshot {
        val cats = (categories.observe(CategoryKind.EXPENSE).first() + categories.observe(CategoryKind.INCOME).first()).map { it.category }
        val accs = accounts.observeAccountsWithBalances().first().map { it.account }.filter { !it.isArchived }
        val prefs = learned.observeAll().first()
        val signedIn = auth.state.value as? AuthState.SignedIn
        val stored = profile.profile.first()
        val name = stored?.displayName
        val remembered = memory?.lines().orEmpty()
        val safeToday = home.observe().first().model?.safe?.leftToday?.minor
        return ContextSnapshot(
            language = Language.EN,
            today = LocalDate.now(clock),
            categories = cats.map { CategoryOption(it.id, it.name, it.kind == CategoryKind.INCOME, it.archived) },
            accounts = accs.map { AccountOption(it.id, it.name, isDefault = it.isPrimary) },
            accountAliases = prefs.filter { it.kind == PreferenceKind.WORD_TO_ACCOUNT }.groupBy({ it.valueId }, { it.word }),
            learned = prefs.map { LearnedHint(it.word, it.valueId) },
            recentEntries = recent(),
            workflows = workflows.cards(),
            identity = Identity(
                names = listOfNotNull(name?.takeIf { it.isNotBlank() }),
                emails = listOfNotNull(signedIn?.accountEmail),
                supportId = signedIn?.supportId,
                // Every cloud call masks these, whether or not the line they come from is sent (HL28, S10b-C7).
                people = remembered.flatMap { line -> line.values.filterKeys { it.startsWith("P") }.values.mapNotNull { it.text } }.distinct(),
                privateAmounts = remembered.flatMap { it.privateAmounts },
            ),
            meanings = meanings(remembered, cats.filterNot { it.archived }),
            profile = profileCard(stored?.createdAt),
            safeToday = safeToday,
            cloud = when {
                signedIn == null -> CloudReadiness.NEEDS_SIGN_IN
                consent != null && !consent.noticeSeen.first() -> CloudReadiness.NEEDS_NOTICE
                else -> CloudReadiness.READY
            },
        )
    }

    /** The three profile-card fields of an explanation (see [ProfileCard]); the profile's other fields never leave the phone. */
    private suspend fun profileCard(since: Instant?): ProfileCard =
        ProfileCard.of(
            encouragingOnly = afterLog.prefs.first().quotes == QuoteMode.ENCOURAGING_ONLY,
            streakDays = home.observe().first().model?.streak?.current ?: 0,
            since = since,
            today = LocalDate.now(clock),
            zone = clock.zone,
        )

    /** "Kapda means clothes" tells the cloud's understanding that "kapda" is the Clothes category (LLD 22 §9.2). */
    private fun meanings(lines: List<MemoryLine>, categories: List<Category>): List<LearnedHint> =
        lines.filter { it.kind == MemoryKind.CATEGORY_MEANING && it.status == MemoryStatus.ACTIVE }.mapNotNull { line ->
            categories.firstOrNull { names(line.text, it.name) }?.let { LearnedHint(line.key, it.id) }
        }

    private fun names(text: String, category: String) =
        Regex(WORD_START + Regex.escape(category) + WORD_END, RegexOption.IGNORE_CASE).containsMatchIn(text)

    /** The last entries of the current period, newest first (edits and deletes by chat, part G). */
    private suspend fun recent(): List<EntryOption> {
        val view = records.observe(periods.prepareCurrent()).first() ?: return emptyList()
        return view.model.days.flatMap { it.rows }.map { it.txn }.sortedByDescending { it.createdAt }.take(RECENT).map {
            EntryOption(it.id, it.amount, it.categoryId, it.occurredOn, it.note)
        }
    }

    private companion object {
        const val RECENT = 5
        const val WORD_START = """(?<![\p{L}\p{M}])"""
        const val WORD_END = """(?![\p{L}\p{M}])"""
    }
}
