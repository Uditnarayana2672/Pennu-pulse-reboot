package app.pennypulse.domain.behaviour

// P17 part G (LLD 23 §7.1): whether a category or a pattern may be suggested for cutting, and who said so.

/** What the user chose: a flexibility from 1 (fixed) to 5, or "leave it alone". */
sealed interface PreferenceValue {
    data class Flexibility(val level: Int) : PreferenceValue

    data object Protect : PreferenceValue

    val stored: String get() = when (this) {
        is Flexibility -> level.toString()
        Protect -> PROTECT
    }

    companion object {
        private const val PROTECT = "protect"
        private val LEVELS = 1..5

        fun parse(stored: String): PreferenceValue? =
            if (stored == PROTECT) Protect else stored.toIntOrNull()?.takeIf { it in LEVELS }?.let(::Flexibility)
    }
}

enum class PreferenceTarget(val stored: String) { CATEGORY("category"), PATTERN("pattern") }

/** [periodId] null is a usual choice, which carries into later periods; otherwise it holds for that budget period only. */
data class SpendPreference(val target: PreferenceTarget, val key: String, val value: PreferenceValue, val periodId: String?)

enum class ChoiceSource {
    /** Committed spend: never a cut candidate, whatever else is said. */
    COMMITTED,

    /** The user said so: it may be quoted as "you said". */
    USER,

    /** A seeded default: used to pick candidates, never shown as the user's words. */
    DEFAULT,

    /** Nobody has said: ask, but only when the user asks for actions (§7.2). */
    UNKNOWN,
}

/** What may be done with a candidate: [flexibility] null when unknown. */
data class Choice(val flexibility: Int?, val protected: Boolean, val source: ChoiceSource) {
    /** May appear in a suggestion. Unknown is not a yes: it is asked about first. */
    val canCut: Boolean get() = !protected && flexibility != null && flexibility > FIXED

    val mustAsk: Boolean get() = source == ChoiceSource.UNKNOWN

    private companion object {
        const val FIXED = 1
    }
}

/** What the phone knows about one candidate. [periodOverride] is `budget_limit.flexibility_override` for the period asked about. */
data class Candidate(
    val categoryId: String,
    val periodId: String,
    val pattern: String? = null,
    val committed: Boolean = false,
    val periodOverride: Int? = null,
    /** The category template's own flexibility, and whether its template is protected by default (Family support, Rent, Health…). */
    val seededFlexibility: Int? = null,
    val seededProtected: Boolean = false,
)

object SpendChoices {
    /**
     * LLD 23 §7.1, first match wins: committed spend; then the most specific thing the user said (pattern this period, pattern
     * usually, category this period, category usually); then the seeded default; else unknown. A choice for another period never
     * applies, and a limit's override is never turned into a usual choice (§7.4).
     */
    fun resolve(candidate: Candidate, preferences: List<SpendPreference>): Choice {
        if (candidate.committed) return Choice(1, protected = true, ChoiceSource.COMMITTED)
        fun said(target: PreferenceTarget, key: String?, periodId: String?) =
            preferences.firstOrNull { it.target == target && it.key == key && it.periodId == periodId }?.value
        val explicit = said(PreferenceTarget.PATTERN, candidate.pattern, candidate.periodId)
            ?: said(PreferenceTarget.PATTERN, candidate.pattern, null)
            ?: said(PreferenceTarget.CATEGORY, candidate.categoryId, candidate.periodId)
            ?: candidate.periodOverride?.let(PreferenceValue::Flexibility)
            ?: said(PreferenceTarget.CATEGORY, candidate.categoryId, null)
        return when {
            explicit is PreferenceValue.Protect -> Choice(null, protected = true, ChoiceSource.USER)
            explicit is PreferenceValue.Flexibility -> Choice(explicit.level, explicit.level <= 1, ChoiceSource.USER)
            candidate.seededProtected -> Choice(candidate.seededFlexibility, protected = true, ChoiceSource.DEFAULT)
            candidate.seededFlexibility != null ->
                Choice(candidate.seededFlexibility, candidate.seededFlexibility <= 1, ChoiceSource.DEFAULT)
            else -> Choice(null, protected = false, ChoiceSource.UNKNOWN)
        }
    }
}
