package app.pennypulse.domain.behaviour

import app.pennypulse.domain.budget.Percent
import app.pennypulse.domain.money.Money
import java.time.LocalDate
import java.time.LocalTime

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

    /** A signed change in money: the sign is written, the amount goes through the slots. */
    data class Change(val money: Money) : FindingValue

    /** A clock time ("3:05 pm"), only from usable time evidence. */
    data class Time(val time: LocalTime) : FindingValue

    /** What a routine may be called (§5.3): the user's words, a part of the day, or similar amounts. Never a guessed item. */
    data class Subject(val key: RoutineKey, val category: String) : FindingValue

    /** "weekdays" or "days". */
    data class Comparable(val dayType: DayType) : FindingValue
}

enum class Noun { ENTRY, DAY, CATEGORY, PURCHASE, PAYMENT, PERIOD }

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

    // Part D: patterns and why (LLD 23 §5.3–5.9)
    CHANGE_TOTAL("change_total"),
    CHANGE_TOO_LITTLE("change_too_little"),
    CHANGE_COMMITMENT("change_commitment"),
    CHANGE_OCCASION("change_occasion"),
    CHANGE_ROUTINE("change_routine"),
    CHANGE_NEW("change_new"),
    CHANGE_RESIDUAL("change_residual"),
    OCCASION("occasion"),
    SAME_DAY("same_day"),
    SEQUENCE("sequence"),
    NOTE_LINK("note_link"),
    SIMILAR_OCCASIONS("similar_occasions"),
    CLUSTER("cluster"),
    ROUTINE("routine"),
    ROUTINE_DORMANT("routine_dormant"),
    BURST("burst"),
    ADD_ON("add_on"),
    SMALL_LEAK("small_leak"),
    SMALL_LEAKS_TOGETHER("small_leaks_together"),
    CATEGORY_DRIFT("category_drift"),
    PRICE_DRIFT("price_drift"),
    PAYDAY("payday"),
    LATE_NIGHT("late_night"),
    PERIOD_START("period_start"),
    DUPLICATE("duplicate"),
    BATCH_LOGGING("batch_logging"),
    THIN_DATA("thin_data"),
    NO_PATTERNS("no_patterns"),
    REPAYMENT_CANDIDATE("repayment_candidate"),

    // Part E: the forecast, its causes and the what-ifs (LLD 23 §6, §6.5)
    FORECAST("forecast"),
    FORECAST_THIN("forecast_thin"),
    HABIT_EXCEEDS_LEFT("habit_exceeds_left"),
    FORECAST_CATEGORY("forecast_category"),
    FORECAST_OVERALL("forecast_overall"),
    HABIT_AHEAD("habit_ahead"),
    WHAT_IF("what_if"),
    SCENARIO_HABIT("scenario_habit"),
    SCENARIO_ALLOWANCE("scenario_allowance"),
    SCENARIO_COMBINED("scenario_combined"),
    FORECAST_DUE("forecast_due"),
    FORECAST_MAKEUP("forecast_makeup"),
    FORECAST_RANGE("forecast_range"),
    EXCESS_REST("excess_rest"),

    // Part F: what a follow-up asks for (LLD 23 §8.6)
    PER_DAY("per_day"),
    WEEKLY("weekly"),

    // Part G: "what can I do?" (LLD 23 §7.3)
    CUT_OPTION("cut_option"),
    CUT_CLOSES("cut_closes"),
    CUT_GAP("cut_gap"),
    CUT_NONE("cut_none"),

    // Part H: money that came back (LLD 23 §4.4)
    PERSONAL_COST("personal_cost"),
    COST_TOTAL("cost_total"),
    ;

    /** Said once at the end, and never crowded out of the answer. */
    val isNote: Boolean get() = this == PERSONAL_COST ||
        this == COST_TOTAL ||
        this == REVIEW_WAITING ||
        this == YEAR_CHOICE ||
        this == BATCH_LOGGING ||
        this == THIN_DATA

    /** Always among the local answer's sentences: the notes, where the period is heading, and the what-if that was asked. */
    val isPinned: Boolean get() = isNote || this == FORECAST || this == FORECAST_THIN || this == WHAT_IF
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
    /** Stays among the local answer's sentences even when there are more findings than it can say. */
    val pinned: Boolean = type.isPinned,
    /** The [PatternSignature] it is about, for names, choices and "don't show this again". */
    val pattern: String? = null,
) {
    val templateKey: String get() = if (variant.isEmpty()) type.key else "${type.key}.$variant"

    /** The same finding in a later run, whatever id it gets there: "Tell me more" skips what was already said. */
    val key: String get() = "$templateKey|${categoryIds.joinToString()}|${metrics.values.joinToString()}"
}

/** What a detector sees (SB13): the slice, the frame, the window's kept entries, the profile and the shared patterns. */
data class DetectorContext(
    val slice: LedgerSlice,
    val frame: QuestionFrame,
    val window: FrameWindow,
    /** The last day of the window that has happened. */
    val lastDay: LocalDate,
    val entries: List<SpendEntry>,
    val profile: BehaviourProfile?,
    val patterns: Patterns,
    val today: LocalDate,
    val rules: BehaviourRules,
    /** The period-end forecast, when the window is the running period. */
    val forecast: ForecastResult?,
    /** Whether an entry belongs to the question's scope and is not excluded. */
    val inScope: (SpendEntry) -> Boolean,
) {
    fun name(categoryId: String?): String = slice.name(categoryId) ?: BehaviourEngine.UNCATEGORISED
}

/** A behaviour idea. It returns findings and touches nothing else: adding one never changes the loop or another detector. */
interface PatternDetector {
    /** The asks this detector answers; it only runs when one of them is in the frame. */
    val asks: Set<SpendAsk>

    fun detect(context: DetectorContext, nextId: () -> String): List<Finding>
}
