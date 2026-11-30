package app.pennypulse.domain.behaviour

import java.time.LocalDate

// P17 part G (LLD 23 §4.2, §7, §10): the user's own choices about their spending, and the signatures they are kept under.

enum class LabelKind(val stored: String) { PATTERN("pattern"), OCCASION("occasion") }

/** A name the user confirmed for a pattern or an occasion (§4.2). It never rewrites a note. */
data class BehaviourLabel(val signature: String, val kind: LabelKind, val label: String, val sourceMessageId: String? = null)

/** "Don't show this again" ([until] null: for good). */
data class Dismissal(val signature: String, val until: LocalDate? = null)

data class SpendChoiceData(
    val preferences: List<SpendPreference> = emptyList(),
    val labels: List<BehaviourLabel> = emptyList(),
    val dismissals: List<Dismissal> = emptyList(),
) {
    /** Whether a finding with this signature is hidden on [today]. A pattern is matched through its signature, drift included. */
    fun hidden(signature: String?, today: LocalDate): Boolean {
        if (signature == null) return false
        val live = dismissals.filter { d -> d.until?.let { today <= it } != false }.map { it.signature }
        return signature in live || PatternSignature.match(signature, live) != null
    }

    fun label(signature: String, kind: LabelKind = LabelKind.PATTERN): String? {
        val stored = labels.filter { it.kind == kind }
        val key = if (kind == LabelKind.PATTERN) PatternSignature.match(signature, stored.map { it.signature }) else signature
        return stored.firstOrNull { it.signature == key }?.label
    }

    /** "What do you call these payments?" has been asked: once per pattern. */
    fun labelAsked(signature: String): Boolean = dismissals.any { it.signature == LABEL_ASKED + signature } ||
        PatternSignature.match(signature, dismissals.mapNotNull { it.signature.removePrefix(LABEL_ASKED).takeIf { s -> s != it.signature } }) != null

    /**
     * The preferences as they apply to one pattern: a choice kept under a signature that has since drifted by one time or amount step
     * is read as this pattern's.
     */
    fun preferencesFor(signature: String?): List<SpendPreference> {
        if (signature == null) return preferences
        val patterns = preferences.filter { it.target == PreferenceTarget.PATTERN }
        val matched = PatternSignature.match(signature, patterns.map { it.key }) ?: return preferences
        return preferences.map { if (it.target == PreferenceTarget.PATTERN && it.key == matched) it.copy(key = signature) else it }
    }

    companion object {
        /** A dismissal that only records the label question; it is not something the user hid. */
        const val LABEL_ASKED = "asked|"
    }
}

/**
 * A pattern's stable name (LLD 23 §10): category, what it is keyed by, its time to 30 minutes, day type and amount band. A rebuild may
 * move the time or amount across one step, so [match] allows one step each; anything further is a new pattern (DS-24).
 */
data class PatternSignature(val categoryId: String?, val key: String, val timeBucket: Int?, val dayType: DayType, val band: Int) {
    val value: String
        get() = listOf(PREFIX, categoryId ?: NONE, key, timeBucket?.toString() ?: NONE, dayType.name.lowercase(), band.toString())
            .joinToString(SEPARATOR)

    private fun near(other: PatternSignature): Int? {
        // [other] is the stored one. Weekend habits were once kept as any-day ones, and the user's choices must stay with them.
        val sameDays = dayType == other.dayType || dayType == DayType.WEEKENDS && other.dayType == DayType.ANY
        if (categoryId != other.categoryId || key != other.key || !sameDays) return null
        if ((timeBucket == null) != (other.timeBucket == null)) return null
        val time = timeBucket?.let { a -> minOf(Math.floorMod(a - checkNotNull(other.timeBucket), BUCKETS), Math.floorMod(other.timeBucket - a, BUCKETS)) } ?: 0
        val amount = Math.abs(band - other.band)
        // A signature of the same day type is nearer than a carried-over one.
        val carried = if (dayType == other.dayType) 0 else 1
        return (time + amount + carried).takeIf { time <= 1 && amount <= 1 }
    }

    /** The note, part of the day, or "" for similar amounts. */
    val words: String? get() = key.removePrefix(WORDS).takeIf { key.startsWith(WORDS) }
    val daypart: Daypart? get() = Daypart.entries.firstOrNull { DAYPART + it.name.lowercase() == key }

    companion object {
        private const val PREFIX = "p"
        private const val SEPARATOR = "|"
        private const val NONE = "-"
        private const val WORDS = "w:"
        private const val DAYPART = "d:"
        private const val AMOUNTS = "a"
        private const val BUCKET_MINUTES = 30
        private const val BUCKETS = 48
        private const val PARTS = 6
        private const val PAISE = 100L

        /** Upper bounds of the amount bands, in whole rupees; the last band is everything above. */
        private val BANDS = longArrayOf(20, 50, 100, 150, 250, 400, 600, 1_000, 1_500, 2_500, 4_000, 6_000, 10_000, 25_000, 100_000)

        fun of(routine: Routine): PatternSignature {
            val key = when (val k = routine.key) {
                is RoutineKey.Words -> WORDS + k.note.replace(SEPARATOR, " ")
                is RoutineKey.Part -> DAYPART + k.daypart.name.lowercase()
                RoutineKey.Amounts -> AMOUNTS
            }
            val band = BANDS.indexOfFirst { routine.typical.minor <= it * PAISE }.takeIf { it >= 0 } ?: BANDS.size
            return PatternSignature(routine.categoryId, key, routine.window?.let { it.center / BUCKET_MINUTES }, routine.dayType, band)
        }

        fun parse(value: String): PatternSignature? {
            val parts = value.split(SEPARATOR)
            if (parts.size != PARTS || parts[0] != PREFIX) return null
            val dayType = DayType.entries.firstOrNull { it.name.lowercase() == parts[4] } ?: return null
            val band = parts[5].toIntOrNull() ?: return null
            return PatternSignature(parts[1].takeIf { it != NONE }, parts[2], parts[3].toIntOrNull(), dayType, band)
        }

        /** The stored signature that is this pattern: itself, else the nearest within one step. */
        fun match(signature: String, stored: List<String>): String? {
            if (signature in stored) return signature
            val wanted = parse(signature) ?: return null
            return stored.mapNotNull { s -> parse(s)?.let(wanted::near)?.let { s to it } }.minByOrNull { it.second }?.first
        }
    }
}

/** What a finding is hidden under (S11-C13 reuse: patterns by their signature). Null for totals, verdicts and notes: never hidden. */
object FindingSignatures {
    private val BY_CATEGORY = setOf(FindingType.CATEGORY_DRIFT, FindingType.PAYDAY, FindingType.LATE_NIGHT, FindingType.PERIOD_START)

    fun of(finding: Finding): String? = when {
        finding.pattern != null -> finding.pattern
        finding.type == FindingType.OCCASION -> (finding.metrics["day"] as? FindingValue.Day)?.let { occasion(it.date, finding.categoryIds.firstOrNull()) }
        finding.type in BY_CATEGORY -> "t|${finding.type.key}|${finding.categoryIds.joinToString(",")}"
        else -> null
    }

    fun occasion(date: LocalDate, categoryId: String?): String = "o|$date|${categoryId ?: "-"}"
}

/** Port: `spend_preference`, `behaviour_label` and `behaviour_dismissal`. Saving the same target again replaces it. */
interface SpendChoiceStore {
    fun observe(): kotlinx.coroutines.flow.Flow<SpendChoiceData>

    suspend fun load(): SpendChoiceData

    suspend fun savePreference(preference: SpendPreference)

    suspend fun saveLabel(label: BehaviourLabel)

    suspend fun dismiss(signature: String, until: LocalDate? = null)

    suspend fun removePreference(target: PreferenceTarget, key: String, periodId: String?)

    suspend fun removeLabel(signature: String, kind: LabelKind)

    /** "Hidden" on the memory screen: shown again. */
    suspend fun restore(signature: String)

    /** "Forget all": every choice, name and hidden item. */
    suspend fun clear()
}
