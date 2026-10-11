package app.pennypulse.domain.onboarding

import app.pennypulse.domain.budget.AllocationInput
import app.pennypulse.domain.budget.AllocationPlan
import app.pennypulse.domain.budget.BucketAllocator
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
    val selectedKeys: Set<String> = OnboardingRules.DEFAULT_SELECTED.toSet(),
)

object OnboardingRules {
    const val DEFAULT_SALARY_DAY = 28

    /** The comp's initial selection: ten of the twelve, EMI and Education left off. */
    val DEFAULT_SELECTED = listOf(
        "food", "groceries", "transport", "rent_housing", "bills", "health", "personal_care", "shopping", "entertainment", "other",
    )

    /** S-ON-2: monthly income above zero, salary date 1..28. */
    fun step1Valid(draft: OnboardingDraft) = (draft.incomeMinor?.minor ?: 0L) > 0 && draft.salaryDay in PeriodPlanner.SALARY_DAY_RANGE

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

    /** The 12 expense starters shown as tiles; `unaccounted_out` is created silently and never offered (S-ON-3). */
    fun choices(templates: List<CategoryTemplate>): List<CategoryTemplate> =
        templates.filter { it.kind == CategoryKind.EXPENSE && it.isStarter && !it.isHidden }.sortedBy { it.sortOrder }

    /** "n of 12 chosen". */
    fun counter(
        draft: OnboardingDraft,
        choices: List<CategoryTemplate>,
    ) = "${draft.selectedKeys.count { k -> choices.any { it.key == k } }} of ${choices.size} chosen"

    fun allocationInputs(draft: OnboardingDraft, templates: List<CategoryTemplate>): List<AllocationInput> =
        choices(templates).filter { it.key in draft.selectedKeys }
            .map { AllocationInput(it.key, it.name, requireNotNull(it.bucket), it.suggestedSharePct ?: 0) }

    /** Step 3 preview (S-ON-4). */
    fun preview(draft: OnboardingDraft, templates: List<CategoryTemplate>): AllocationPlan =
        BucketAllocator.allocate(draft.incomeMinor ?: Money.ZERO, allocationInputs(draft, templates))
}

data class PlannedCategory(val id: String, val template: CategoryTemplate, val pinned: Boolean)

data class PlannedLimit(val id: String, val categoryId: String, val limit: Money)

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
)

class OnboardingPlanner(private val clock: Clock, private val ids: IdGenerator) {
    private val periods = PeriodPlanner(clock)

    fun plan(draft: OnboardingDraft, templates: List<CategoryTemplate>): OnboardingPlan {
        require(OnboardingRules.step1Valid(draft)) { "income and salary date are required" }
        require(OnboardingRules.step2Valid(draft)) { "choose at least one category" }
        val income = requireNotNull(draft.incomeMinor)
        val choices = OnboardingRules.choices(templates)
        val chosen = choices.filter { it.key in draft.selectedKeys }
        require(chosen.isNotEmpty()) { "none of the chosen categories exist" }

        // Chosen expense categories, then every income starter and the silent system pair (S-ON-3).
        val toCreate = chosen + templates.filter { it.kind == CategoryKind.INCOME && it.isStarter } +
            templates.filter { it.key == "unaccounted_out" }
        val planned = toCreate.sortedWith(compareBy({ it.kind }, { it.sortOrder })).map {
            PlannedCategory(ids.newId(), it, pinned = it.key in CategoryTemplate.PINNED_KEYS)
        }
        val idByKey = planned.associate { it.template.key to it.id }

        val allocation = OnboardingRules.preview(draft, templates)
        val limits = allocation.rows.map { PlannedLimit(ids.newId(), idByKey.getValue(it.key), it.limit) }

        val today = LocalDate.now(clock)
        val period = periods.firstPeriod(ids.newId(), draft.salaryDay, today)
        return OnboardingPlan(
            profile = ProfilePlan(draft.salaryDay, income, clock.zone.id, period.startsOn, Instant.now(clock)),
            categories = planned,
            period = period,
            income = income,
            percentages = allocation.percentages,
            limits = limits,
            allocation = allocation,
            firstCategoryId = idByKey.getValue(chosen.first().key),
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
