package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.detectors.subjectClaims
import app.pennypulse.domain.money.Money
import java.time.LocalDate

/**
 * Suggestions for "what can I do?" (LLD 23 §7.3, SB10): how often, never what to buy. [options] are habits the user or a seeded
 * default allows; [question] is the biggest candidate when nobody has said whether it can be reduced (§7.2). [gap] is what the asked
 * scope is heading over by. Nothing here changes a budget, a preference or an entry.
 */
data class CutPlan(
    val options: List<HabitForecast>,
    val question: HabitForecast?,
    val gap: Money,
    /** A habit that may be cut exists, but isn't expected again before the period ends: "it's fixed or you keep it" would be untrue. */
    val noneLeft: Boolean = false,
) {
    /** What would still be over with every offered habit skipped for the rest of the period. */
    val remaining: Money get() = (gap - Money(options.sumOf { it.remaining.minor })).coerceAtLeast(Money.ZERO)

    fun findings(window: Pair<LocalDate, LocalDate>, nextId: () -> String): List<Finding> {
        val found = options.take(MAX_OPTIONS).map { habit ->
            Finding(
                nextId(),
                FindingType.CUT_OPTION,
                mapOf(
                    "subject" to FindingValue.Subject(habit.routine.shownAs, habit.categoryName),
                    "half" to FindingValue.Amount(Money(habit.remaining.minor / 2)),
                    "all" to FindingValue.Amount(habit.remaining),
                ),
                categoryIds = listOfNotNull(habit.routine.categoryId),
                window = window,
                evidence = habit.routine.members.map { it.id },
                level = EvidenceLevel.INFERRED,
                contribution = habit.remaining,
                nature = SpendNature.ROUTINE,
                allowedClaims = subjectClaims(habit.routine.key),
                pinned = true,
                pattern = habit.routine.signature,
            )
        }
        val summary = when {
            options.isEmpty() && question == null -> total(FindingType.CUT_NONE, nothingVariant(), window, nextId)
            options.isEmpty() || gap.isZero -> null
            remaining.isZero -> total(FindingType.CUT_CLOSES, "", window, nextId)
            else -> total(FindingType.CUT_GAP, "", window, nextId)
        }
        return found + listOfNotNull(summary)
    }

    private fun nothingVariant() = when {
        noneLeft -> if (gap.isZero) "later" else "later_over"
        gap.isZero -> ""
        else -> "over"
    }

    private fun total(type: FindingType, variant: String, window: Pair<LocalDate, LocalDate>, nextId: () -> String) = Finding(
        nextId(),
        type,
        mapOf("gap" to FindingValue.Amount(gap), "left" to FindingValue.Amount(remaining)),
        variant,
        window = window,
        level = EvidenceLevel.INFERRED,
        pinned = true,
    )

    companion object {
        const val MAX_OPTIONS = 2

        fun of(forecast: ForecastResult): CutPlan {
            val scope = if (forecast.scopeNames.isEmpty()) forecast.overall else forecast.scope
            // Biggest saving first; committed, protected and hidden habits are never candidates (DS-22).
            val open = forecast.habits.filter { !it.hidden && it.flexible }
            val candidates = open.filter { it.remaining.minor > 0 }.sortedByDescending { it.remaining }
            val options = candidates.filter { it.choice.canCut }
            return CutPlan(
                options,
                candidates.firstOrNull()?.takeIf { it.choice.mustAsk },
                scope.excess,
                noneLeft = candidates.isEmpty() && open.isNotEmpty(),
            )
        }
    }
}
