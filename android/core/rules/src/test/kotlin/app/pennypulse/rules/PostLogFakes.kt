package app.pennypulse.rules

import app.pennypulse.domain.content.ContentHistory
import app.pennypulse.domain.content.ContentItem
import app.pennypulse.domain.content.ContentTone
import app.pennypulse.domain.content.ContentType
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.AfterLogPrefs
import app.pennypulse.domain.rules.AmountStat
import app.pennypulse.domain.rules.CategoryFact
import app.pennypulse.domain.rules.CategoryUse
import app.pennypulse.domain.rules.EntryFact
import app.pennypulse.domain.rules.InsightLimits
import app.pennypulse.domain.rules.KeywordAmountStat
import app.pennypulse.domain.rules.KeywordCategoryStat
import app.pennypulse.domain.rules.PeriodFact
import app.pennypulse.domain.rules.PostLogHistory
import app.pennypulse.domain.rules.PostLogLimits
import app.pennypulse.domain.rules.PostLogReader
import app.pennypulse.domain.rules.QuoteLimits
import app.pennypulse.domain.rules.RuleStatsReader
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow

/** A clock the tests can move, so a session can run out. */
class TestClock(var now: Instant = Instant.parse("2026-08-11T06:00:00Z")) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this

    override fun instant(): Instant = now
}

fun quoteItem(id: String, situation: String, tone: ContentTone, lang: String = "en", body: String = "Body of $id.") =
    ContentItem(id, ContentType.QUOTE, lang, listOf(situation), tone, body, "Penny Pulse")

fun wordingItem(id: String, situation: String, body: String, lang: String = "en") =
    ContentItem(id, ContentType.INSIGHT_TEXT, lang, listOf(situation), null, body, null)

class FakePrefs(initial: AfterLogPrefs = AfterLogPrefs()) : AfterLogPreferences {
    private val flow = MutableStateFlow(initial)
    var value: AfterLogPrefs
        get() = flow.value
        set(v) {
            flow.value = v
        }
    override val prefs get() = flow

    override suspend fun set(prefs: AfterLogPrefs) {
        flow.value = prefs
    }
}

class FakeLimits(var quotes: QuoteLimits = QuoteLimits(), var insights: InsightLimits = InsightLimits()) : PostLogLimits {
    override fun quotes() = quotes

    override fun insights() = insights
}

class FakeContentHistory(val shown: MutableMap<String, Instant> = mutableMapOf()) : ContentHistory {
    val recorded = mutableListOf<String>()

    override suspend fun lastShown(type: ContentType): Map<String, Instant> = shown.toMap()

    override suspend fun record(id: String, type: ContentType, at: Instant) {
        recorded += id
        shown[id] = at
    }
}

/** What the post-log rules read, set up per test. [entries] are live rows; the saved one is among them, as it is after a commit. */
class FakeHistory : PostLogHistory {
    val categories = mutableMapOf<String, CategoryFact>()
    var entries = listOf<EntryFact>()
    var period: PeriodFact? = null
    var streak = 0
    var noSpend = 0

    override suspend fun category(categoryId: String) = categories[categoryId]

    override suspend fun entries(from: LocalDate, to: LocalDate) = entries.filter { it.occurredOn in from..to }

    override suspend fun period(txnId: String) = period

    override suspend fun streak() = streak

    override suspend fun noSpendDays(from: LocalDate, to: LocalDate) = noSpend
}

class FakeStats(var usual: AmountStat? = null) : RuleStatsReader {
    override suspend fun keywordCategories(keywords: Collection<String>) = emptyList<KeywordCategoryStat>()

    override suspend fun keywordAmounts(keywords: Collection<String>) = emptyList<KeywordAmountStat>()

    override suspend fun categoryAmount(categoryId: String) = usual

    override suspend fun suppressed(patternKeys: Collection<String>) = emptySet<String>()
}

class FakeReader(var use: CategoryUse? = null) : PostLogReader {
    override suspend fun categoryUseAfterSave(txnId: String) = use
}

fun entry(category: String?, amount: Long, daysAgo: Long = 0, direction: TxnDirection = TxnDirection.OUT) =
    EntryFact(category, direction, amount, TODAY.minusDays(daysAgo))
