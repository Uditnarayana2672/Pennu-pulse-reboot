package app.pennypulse.domain.onboarding

import app.pennypulse.domain.budget.AllocationInput
import app.pennypulse.domain.budget.AllocationPlan
import app.pennypulse.domain.budget.AllocationRow
import app.pennypulse.domain.budget.BucketAllocator
import app.pennypulse.domain.category.NameNormalizer
import app.pennypulse.domain.debt.DebtInput
import app.pennypulse.domain.debt.DebtSchedule
import app.pennypulse.domain.debt.DebtTypeRules
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.model.CategoryKind
import app.pennypulse.domain.model.CategoryTemplate
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodPlanner
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.repo.IdGenerator
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/** What the user has typed so far. Nothing is written until "Create my budget" (S-ON-5). */
data class OnboardingDraft(
    val incomeMinor: Money? = null,
    val salaryDay: Int = OnboardingRules.DEFAULT_SALARY_DAY,
    val selectedKeys: Set<String> = emptySet(),
    /** Catalogue categories added from "Others" (not starters): offered as tiles alongside the starters. */
    val addedKeys: Set<String> = emptySet(),
    /** Categories the user named themselves; keys start with [CategoryTemplate.CUSTOM_PREFIX]. */
    val custom: List<CategoryTemplate> = emptyList(),
    /** The amount the user set per category on step 3; a missing key means no limit. Null means "use the suggested split". */
    val limits: Map<String, Money>? = null,
    /**
     * Debts added from the "EMI & Loans" tile's mini-form, by the key of the custom Debt category each became (P18). Those categories
     * are not tiles and have no amount field on step 3: their limit is worked out from the schedule.
     */
    val debts: Map<String, DebtInput> = emptyMap(),
)

object OnboardingRules {
    const val DEFAULT_SALARY_DAY = 1

    /** The comp's sample selection, kept for tests and fixtures only: the app starts with nothing selected. */
    val COMP_SEED_SELECTION = setOf(
        "food", "groceries", "transport", "rent_housing", "bills", "health", "personal_care", "shopping", "entertainment", "other",
    )

    /** Never offered as a tile: users pick a real category from "Others" or create their own instead. */
    private const val OTHER_KEY = "other"

    private fun offerable(t: CategoryTemplate) = t.kind == CategoryKind.EXPENSE && !t.isHidden && t.key != OTHER_KEY

    /** S-ON-2: monthly income above zero, salary date 1..28 or the last day of the month. */
    fun step1Valid(draft: OnboardingDraft) = (draft.incomeMinor?.minor ?: 0L) > 0 && PeriodPlanner.isValidSalaryDay(draft.salaryDay)

    /** Keeps digits and at most one decimal point with two decimals: what a rupee amount field may hold. */
    fun sanitizeIncomeInput(raw: String): String {
        val digitsAndDot = raw.filter { it in '0'..'9' || it == '.' }
        val dot = digitsAndDot.indexOf('.')
        if (dot < 0) return digitsAndDot.take(11)
        val whole = digitsAndDot.substring(0, dot).take(11)
        val frac = digitsAndDot.substring(dot + 1).replace(".", "").take(2)
        return "$whole.$frac"
    }

    /** The typed income as money, or null when empty, zero, malformed or above the entry cap (C-02). */
    fun parseIncome(text: String): Money? =
        (app.pennypulse.domain.money.ExpressionEvaluator.evaluate(text) as? app.pennypulse.domain.money.ExpressionResult.Ok)
            ?.amount?.takeIf { it.minor > 0 }

    /** S-ON-3: at least one expense category. */
    fun step2Valid(draft: OnboardingDraft) = draft.selectedKeys.isNotEmpty()

    /**
     * The tiles on step 2: the expense starters (except Other), then anything added from "Others", then the user's own.
     * `unaccounted_out` is created silently and never offered (S-ON-3).
     */
    fun choices(templates: List<CategoryTemplate>, draft: OnboardingDraft = OnboardingDraft()): List<CategoryTemplate> =
        templates.filter { offerable(it) && (it.isStarter || it.key in draft.addedKeys) }.sortedBy { it.sortOrder } +
            draft.custom.filter { it.key !in draft.debts }

    /** What "Others" offers: catalogue expense categories not already on screen. */
    fun moreChoices(templates: List<CategoryTemplate>, draft: OnboardingDraft): List<CategoryTemplate> {
        val shown = choices(templates, draft).map { it.key }.toSet()
        return templates.filter { offerable(it) && it.key !in shown }.sortedBy { it.sortOrder }
    }

    /** A new category's name: trimmed, non-blank, and not the name of any expense category already offered or added. */
    fun customNameError(name: String, templates: List<CategoryTemplate>, draft: OnboardingDraft): CustomNameError? {
        val n = NameNormalizer.normalize(name)
        return when {
            n.isEmpty() -> CustomNameError.BLANK
            (templates.filter { it.kind == CategoryKind.EXPENSE } + draft.custom).any { NameNormalizer.normalize(it.name) == n } ->
                CustomNameError.DUPLICATE
            else -> null
        }
    }

    fun customTemplate(key: String, name: String, bucket: Bucket, sortOrder: Int): CategoryTemplate = CategoryTemplate(
        key = key,
        kind = CategoryKind.EXPENSE,
        name = name.trim(),
        shortLabel = name.trim(),
        icon = CategoryTemplate.CUSTOM_ICON,
        colour = CategoryTemplate.CUSTOM_COLOUR,
        bucket = bucket,
        // DT-C3: a Debt category is always flexibility 1, even one the user names at onboarding.
        flexibility = DebtTypeRules.flexibilityFor(bucket, CategoryTemplate.CUSTOM_FLEXIBILITY),
        suggestedSharePct = null,
        sortOrder = sortOrder,
        isStarter = false,
    )

    /** "n of m chosen". */
    fun counter(
        draft: OnboardingDraft,
        choices: List<CategoryTemplate>,
    ) = "${draft.selectedKeys.count { k -> choices.any { it.key == k } }} of ${choices.size} chosen"

    /** Every expense category the user picked, starters or not, in tile order. */
    fun chosen(draft: OnboardingDraft, templates: List<CategoryTemplate>): List<CategoryTemplate> =
        (templates.filter { it.kind == CategoryKind.EXPENSE && !it.isHidden }.sortedBy { it.sortOrder } + draft.custom)
            .filter { it.key in draft.selectedKeys }

    fun allocationInputs(draft: OnboardingDraft, templates: List<CategoryTemplate>): List<AllocationInput> =
        chosen(draft, templates).map { AllocationInput(it.key, it.name, requireNotNull(it.bucket), it.suggestedSharePct ?: 0) }

    /** The suggested split (S-ON-4): the placeholder of each amount field on step 3, and what "Use suggested amounts" fills in. */
    fun suggested(draft: OnboardingDraft, templates: List<CategoryTemplate>): AllocationPlan =
        withoutDebts(draft, BucketAllocator.allocate(draft.incomeMinor ?: Money.ZERO, allocationInputs(draft, templates)))

    /** Step 3 asks for no amount on a debt added at onboarding: its limit comes from its schedule. */
    private fun withoutDebts(draft: OnboardingDraft, plan: AllocationPlan) = plan.copy(rows = plan.rows.filter { it.key !in draft.debts })

    /** Step 3: one row per chosen category with the amount the user set (zero when blank), or the suggested split when [OnboardingDraft.limits] is null. */
    fun preview(draft: OnboardingDraft, templates: List<CategoryTemplate>): AllocationPlan {
        val suggestion = suggested(draft, templates)
        val limits = draft.limits ?: return suggestion
        val rows = chosen(draft, templates).filter { it.key !in draft.debts }
            .map { AllocationRow(it.key, it.name, requireNotNull(it.bucket), limits[it.key] ?: Money.ZERO) }
        val allocated = Money(rows.sumOf { it.limit.minor })
        return AllocationPlan(suggestion.percentages, rows, allocated, (draft.incomeMinor ?: Money.ZERO) - allocated)
    }
}

enum class CustomNameError { BLANK, DUPLICATE }

data class PlannedCategory(val id: String, val template: CategoryTemplate, val pinned: Boolean)

data class PlannedLimit(val id: String, val categoryId: String, val limit: Money)

/** A debt to write with its category (P18). */
data class PlannedDebt(val categoryId: String, val input: DebtInput)

data class ProfilePlan(val salaryDay: Int, val monthlyIncome: Money, val timezone: String, val effectiveFrom: LocalDate, val completedAt: Instant)

/** Everything the single onboarding transaction writes (S-ON-5, S-ON-6). */
data class OnboardingPlan(
    val profile: ProfilePlan,
    val categories: List<PlannedCategory>,
    val period: PeriodSpan,
    val income: Money,
    val percentages: BucketPercentages,
    val limits: List<PlannedLimit>,
    val allocation: AllocationPlan,
    /** The category the + page opens with (S-ON-6). */
    val firstCategoryId: String,
    /** Debts added at onboarding (P18); their limits are already among [limits]. */
    val debts: List<PlannedDebt> = emptyList(),
)

class OnboardingPlanner(private val clock: Clock, private val ids: IdGenerator) {
    private val periods = PeriodPlanner(clock)

    fun plan(draft: OnboardingDraft, templates: List<CategoryTemplate>): OnboardingPlan {
        require(OnboardingRules.step1Valid(draft)) { "income and salary date are required" }
        require(OnboardingRules.step2Valid(draft)) { "choose at least one category" }
        val income = requireNotNull(draft.incomeMinor)
        val chosen = OnboardingRules.chosen(draft, templates)
        require(chosen.isNotEmpty()) { "none of the chosen categories exist" }

        // Chosen expense categories, then every income starter and the silent system pair (S-ON-3).
        val toCreate = chosen + templates.filter { it.kind == CategoryKind.INCOME && it.isStarter } +
            templates.filter { it.key == "unaccounted_out" }
        val planned = toCreate.sortedWith(compareBy({ it.kind }, { it.sortOrder })).map {
            PlannedCategory(ids.newId(), it, pinned = it.key in CategoryTemplate.PINNED_KEYS)
        }
        val idByKey = planned.associate { it.template.key to it.id }

        val allocation = OnboardingRules.preview(draft, templates)
        // A blank amount means no limit yet: the category is created, the limit row is not.
        val handSet = allocation.rows.filter { it.limit.minor > 0 }.map { PlannedLimit(ids.newId(), idByKey.getValue(it.key), it.limit) }

        val today = LocalDate.now(clock)
        val period = periods.firstPeriod(ids.newId(), draft.salaryDay, today)
        // P18: a debt's limit for the first period is worked out from its schedule, never asked for.
        val schedule = DebtSchedule(clock)
        val debts = draft.debts.map { (key, input) -> PlannedDebt(idByKey.getValue(key), input) }
        val derived = debts.mapNotNull { d ->
            schedule.periodLimit(d.input.toDetail(d.categoryId, today), period, Money.ZERO)?.takeIf { it.minor > 0 }
                ?.let { PlannedLimit(ids.newId(), d.categoryId, it) }
        }
        val limits = handSet + derived
        return OnboardingPlan(
            profile = ProfilePlan(draft.salaryDay, income, clock.zone.id, period.startsOn, Instant.now(clock)),
            categories = planned,
            period = period,
            income = income,
            percentages = allocation.percentages,
            limits = limits,
            allocation = allocation,
            firstCategoryId = idByKey.getValue(chosen.first().key),
            debts = debts,
        )
    }
}

data class DataCounts(val transactions: Int, val categories: Int, val periods: Int, val limits: Int) {
    val hasAny: Boolean get() = transactions + categories + periods + limits > 0
}

sealed interface ReplayDecision {
    /** No profile yet: the normal first run. */
    data object FirstRun : ReplayDecision

    /** A profile exists but holds no data: safe to run again, updating only `onboarding_completed_at` (ADR-12). */
    data object ReplayWithoutData : ReplayDecision

    /** Data exists: replaying would create a second overlapping budget, so offer "Delete all data" instead (S-ON-9). */
    data class Blocked(val counts: DataCounts) : ReplayDecision
}

object ReplayGuard {
    fun decide(profileExists: Boolean, counts: DataCounts): ReplayDecision = when {
        !profileExists && !counts.hasAny -> ReplayDecision.FirstRun
        counts.hasAny -> ReplayDecision.Blocked(counts)
        else -> ReplayDecision.ReplayWithoutData
    }
}
