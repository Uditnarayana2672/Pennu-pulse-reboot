package app.pennypulse.domain.behaviour

import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import java.time.LocalDate

/** How sure Penny is of a claim about the user's life (LLD 23 §5.10, SB4). */
enum class EvidenceLevel { OBSERVED, INFERRED, USER_CONFIRMED }

/** What wording a finding allows (§5.10). Totals, counts, rankings and dates always; the rest need evidence (part D's claim guard). */
enum class Claim { LEDGER, SAME_DAY, TIME, SEQUENCE, PLACE, PURPOSE, ITEM, ALWAYS }

/** A finding's named value. Amounts stay [Money] here; the phone turns them into refs before anything leaves it (HL5). */
sealed interface FindingValue {
    data class Amount(val money: Money) : FindingValue

    data class Count(val n: Int) : FindingValue

    /** A count with its noun, written in the language's singular or plural ("1 entry", "3 entries", "3 दिनों"). */
    data class Counted(val n: Int, val noun: Noun) : FindingValue

    data class Day(val date: LocalDate) : FindingValue

    /** A whole percent of something named by the template ("of its budget"). */
    data class Pct(val percent: Percent) : FindingValue

    /** Category names (public), joined by the language's "and". */
    data class Names(val names: List<String>) : FindingValue

    /** The user's note as typed: quoted data, masked like any note before it leaves the phone. */
    data class Note(val text: String) : FindingValue

    /** Several days, joined by "and". */
    data class Days(val dates: List<LocalDate>) : FindingValue
}

enum class Noun { ENTRY, DAY, CATEGORY, PURCHASE }

/** Every finding type and its sentence template key (SB3). Adding one = a type, a template per language and golden cases (SB13). */
enum class FindingType(val key: String) {
    TOTAL("total"),
    NOTHING_SPENT("nothing_spent"),
    RANK("rank"),
    RANK_TIE("rank_tie"),
    RANK_SHORT("rank_short"),
    PEAK_DAY("peak_day"),
    PEAK_DAY_TIE("peak_day_tie"),
    BIGGEST_ENTRY("biggest_entry"),
    OVER_LIMIT("over_limit"),
    ZERO_LIMIT("zero_limit"),
    OVER_PACE("over_pace"),
    AHEAD_OF_PACE("ahead_of_pace"),
    CLOSEST_TO_LIMIT("closest_to_limit"),
    ALL_WITHIN("all_within"),
    FIXED_PAID("fixed_paid"),
    FIXED_DUE("fixed_due"),
    FIXED_OVER_PLAN("fixed_over_plan"),
    NO_LIMIT("no_limit"),
    NO_BUDGETS("no_budgets"),
    OVERALL_PLAN("overall_plan"),
    DAILY_ALLOWANCE("daily_allowance"),
    REVIEW_WAITING("review_waiting"),
    YEAR_CHOICE("year_choice"),
}

/**
 * The stable output of the engine (LLD 23 §5.2). Playbooks, templates, the model and the UI only ever see findings. [variant] picks a
 * sentence of the type's template ("day", "scoped", ...); [rank] orders the answer (lower first).
 */
data class Finding(
    val id: String,
    val type: FindingType,
    val metrics: Map<String, FindingValue>,
    val variant: String = "",
    val categoryIds: List<String> = emptyList(),
    val window: Pair<LocalDate, LocalDate>? = null,
    /** Entry ids behind the finding; they never leave the phone (S11-C16). */
    val evidence: List<String> = emptyList(),
    val level: EvidenceLevel = EvidenceLevel.OBSERVED,
    val contribution: Money? = null,
    /** Two findings sharing entries carry the same group and are never added together (P3). */
    val overlapGroup: String? = null,
    val nature: SpendNature? = null,
    val allowedClaims: Set<Claim> = setOf(Claim.LEDGER, Claim.SAME_DAY),
    val rank: Int = 0,
) {
    val templateKey: String get() = if (variant.isEmpty()) type.key else "${type.key}.$variant"
}

/** What a detector sees (SB13): the slice, the frame, the window's kept entries and the profile. */
data class DetectorContext(
    val slice: LedgerSlice,
    val frame: QuestionFrame,
    val window: FrameWindow,
    val entries: List<SpendEntry>,
    val profile: BehaviourProfile?,
    val today: LocalDate,
    val rules: BehaviourRules,
)

/** A behaviour idea (routine, add-on, small leak, occasion: part D). It returns findings and touches nothing else. */
fun interface PatternDetector {
    fun detect(context: DetectorContext, nextId: () -> String): List<Finding>
}
