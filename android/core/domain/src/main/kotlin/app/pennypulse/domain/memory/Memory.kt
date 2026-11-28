package app.pennypulse.domain.memory

import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

// P16b part I (LLD 22 §11): what Penny has learned from the user's own words, kept on the phone.

/** The kinds Penny may keep (LLD 22 §11.1). Anything else, sensitive facts included, is never saved. */
enum class MemoryKind(val stored: String) {
    PERSON("person"),
    CATEGORY_MEANING("category_meaning"),
    PREFERENCE("preference"),
    ROUTINE("routine"),
    GOAL("goal"),
    ;

    companion object {
        fun parse(stored: String): MemoryKind? = entries.firstOrNull { it.stored == stored }
    }
}

enum class MemoryStatus(val stored: String) {
    /** A goal waiting for "Keep this goal?". It is not used until the user says yes. */
    PROPOSED("proposed"),
    ACTIVE("active"),
}

/** What a placeholder in a stored line stands for: words (a name), or an amount in minor units. Kept on the phone. */
data class MemoryValue(val text: String? = null, val minor: Long? = null) {
    fun display(): String = minor?.let { MoneyFormatter.format(Money(it)) } ?: text.orEmpty()
}

/** `{P1}`, `{G.1}`, `{M.2}`, `{INCOME_1}`: a placeholder as it is written in masked text. */
val PLACEHOLDER = Regex("""\{[A-Z][A-Za-z0-9_.]*\}""")

/** [masked] with every placeholder [values] knows put back. */
fun unmask(masked: String, values: Map<String, MemoryValue>): String =
    PLACEHOLDER.replace(masked) { values[it.value.removeSurrounding("{", "}")]?.display() ?: it.value }

/**
 * One thing Penny remembers. [textMasked] with [values] gives the words back. The evidence is [sourceStart] until [sourceEnd] of
 * the user's message [sourceMessageId]; the line stays when that chat is deleted (AL-65).
 */
data class MemoryLine(
    val id: String,
    val kind: MemoryKind,
    val key: String,
    val textMasked: String,
    val values: Map<String, MemoryValue>,
    val status: MemoryStatus,
    val sourceMessageId: String,
    val sourceStart: Int,
    val sourceEnd: Int,
    val createdAt: Instant,
    val lastUsedAt: Instant? = null,
    val announcedAt: Instant? = null,
) {
    val text: String get() = unmask(textMasked, values)

    /** The person this line is about, for masking their name everywhere (HL28). */
    val person: String? get() = if (kind == MemoryKind.PERSON) key.substringBefore(':').let { name -> personName(name) } else null

    private fun personName(lower: String): String? = values.values.firstNotNullOfOrNull { v -> v.text?.takeIf { it.lowercase() == lower } }

    /** A goal's amounts never leave the phone as figures (S10b-C7). */
    val privateAmounts: List<Money> get() = if (kind == MemoryKind.GOAL) values.values.mapNotNull { v -> v.minor?.let(::Money) } else emptyList()
}

enum class AdviceSource(val stored: String) {
    PROPOSAL("proposal"),
    CHIP("chip"),
}

/** One piece of advice the user took (LLD 22 §11.4). Code adds the outcome when the period it is judged on has ended. */
data class AdviceEntry(
    val id: String,
    val textMasked: String,
    val values: Map<String, MemoryValue>,
    val playbookId: String?,
    val source: AdviceSource,
    val advisedOn: LocalDate,
    val periodId: String?,
    val categoryId: String?,
    val outcome: String? = null,
) {
    val text: String get() = unmask(textMasked, values)
}

object MemoryRules {
    /** LLD 22 §11.1: the oldest unused line goes first. */
    const val MAX_LINES = 40

    /** LLD 22 §11.2: C4 carries at most this many lines, and the last few pieces of advice. */
    const val CONTEXT_LINES = 10
    const val CONTEXT_ADVICE = 3

    /** LLD 22 §11.3: a reflection that can't run is dropped after this long (P16b Phase 0 Q3). */
    val REFLECT_WITHIN: Duration = Duration.ofDays(7)
    const val MIN_USER_MESSAGES = 2
}

/** Port: Penny's memory and advice log (`penny_memory`, `penny_advice`). Forgetting deletes at once (P16b Phase 0 Q1). */
interface MemoryStore {
    /** Every line, newest first. */
    fun observeLines(): Flow<List<MemoryLine>>

    suspend fun lines(): List<MemoryLine>

    /** Adds [line]; one of the same kind and key is replaced. Past [MemoryRules.MAX_LINES] the oldest unused lines are dropped. */
    suspend fun save(line: MemoryLine)

    suspend fun remove(id: String)

    /** "Keep this goal?" answered yes. */
    suspend fun keep(id: String)

    suspend fun markUsed(ids: Collection<String>)

    /** The "Penny remembered N things" line, or the goal card, has been shown for these. */
    suspend fun markAnnounced(ids: Collection<String>)

    /** "Forget all": every line and the whole advice log (AL-33). */
    suspend fun clear()

    suspend fun addAdvice(entry: AdviceEntry)

    /** Newest first. */
    suspend fun advice(): List<AdviceEntry>

    suspend fun setOutcome(id: String, outcome: String)
}
