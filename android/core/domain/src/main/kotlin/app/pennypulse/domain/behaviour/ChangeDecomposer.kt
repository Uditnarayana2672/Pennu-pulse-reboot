package app.pennypulse.domain.behaviour

import app.pennypulse.domain.money.Money

enum class ChangeKind { COMMITMENT, OCCASION, ROUTINE, NEW_ROUTINE, RESIDUAL }

/**
 * One part of why a number moved (LLD 23 §5.7). [frequency] + [price] = [contribution] when the part could be split into how often
 * and how much; both are null when it couldn't. [daysNow] and [daysBefore] are purchase days ([daysBefore] summed over the baseline
 * windows, so it may be compared only after dividing by [ChangeBreakdown.baselineWindows]).
 */
data class ChangePart(
    val kind: ChangeKind,
    val contribution: Money,
    val frequency: Money?,
    val price: Money?,
    val daysNow: Int,
    val daysBefore: Int,
    val categoryId: String?,
    val routine: Routine?,
    val entries: List<SpendEntry>,
)

/**
 * Δ = current − baseline, explained in order: commitments, occasions, routines, new routines, then the rest. Each rupee is removed
 * before the next step, and the residual is defined as what is left, so Σ parts = Δ exactly (the property).
 */
data class ChangeBreakdown(val current: Money, val baseline: Money, val baselineWindows: Int, val parts: List<ChangePart>) {
    val delta: Money get() = current - baseline
    val residual: ChangePart get() = parts.single { it.kind == ChangeKind.RESIDUAL }
}

object ChangeDecomposer {
    /**
     * [current] and [baselines] (one list per baseline window, averaged) are already scoped and exclusion-filtered. [splittable] is
     * false when too few days were observed on either side to speak of how often.
     */
    fun decompose(current: List<SpendEntry>, baselines: List<List<SpendEntry>>, patterns: Patterns, splittable: Boolean): ChangeBreakdown {
        val windows = baselines.size
        require(windows > 0) { "a comparison needs a baseline" }
        val currentSum = sum(current)
        val baselineAll = baselines.flatten()
        val baselineSum = sum(baselineAll) / windows
        var rest = current
        var restBefore = baselines
        val parts = mutableListOf<ChangePart>()

        fun take(kind: ChangeKind, categoryId: String?, routine: Routine?, split: Boolean, match: (SpendEntry) -> Boolean) {
            val now = rest.filter(match)
            val before = restBefore.map { it.filter(match) }
            rest = rest - now.toSet()
            restBefore = restBefore.map { list -> list.filterNot(match) }
            if (now.isEmpty() && before.all { it.isEmpty() }) return
            parts += part(kind, categoryId, routine, now, before, windows, split && splittable)
        }

        val committed = { e: SpendEntry -> patterns.natureOf(e) == SpendNature.COMMITTED }
        (current + baselineAll).filter(committed).map { it.categoryId }.distinct().forEach { id ->
            take(ChangeKind.COMMITMENT, id, null, false) { committed(it) && it.categoryId == id }
        }
        val occasion = { e: SpendEntry -> patterns.natureOf(e) == SpendNature.OCCASION }
        (current + baselineAll).filter(occasion).map { it.categoryId }.distinct().forEach { id ->
            take(ChangeKind.OCCASION, id, null, false) { occasion(it) && it.categoryId == id }
        }
        // Routines seen in the baseline first, then the ones that are new this window.
        val (known, new) = patterns.routines.partition { routine -> baselineAll.any(routine::matches) }
        known.forEach { r -> take(ChangeKind.ROUTINE, r.categoryId, r, true, r::matches) }
        new.forEach { r -> take(ChangeKind.NEW_ROUTINE, r.categoryId, r, false, r::matches) }

        val residualValue = currentSum - baselineSum - parts.sumOf { it.contribution.minor }
        val residual = part(ChangeKind.RESIDUAL, null, null, rest, restBefore, windows, splittable)
        parts += residual.copy(
            contribution = Money(residualValue),
            // The residual absorbs the paisa an average rounds away, so its split must still add up to it.
            price = residual.frequency?.let { Money(residualValue - it.minor) },
        )
        return ChangeBreakdown(Money(currentSum), Money(baselineSum), windows, parts)
    }

    /**
     * For a group with purchase days d and average per purchase day p: frequency = (d1 − d0) × p0, price = d1 × (p1 − p0), and the
     * two add up to Δ. In whole paise: frequency is computed and price is what remains.
     */
    private fun part(
        kind: ChangeKind,
        categoryId: String?,
        routine: Routine?,
        now: List<SpendEntry>,
        before: List<List<SpendEntry>>,
        windows: Int,
        split: Boolean,
    ): ChangePart {
        val nowSum = sum(now)
        val beforeSum = sum(before.flatten())
        val contribution = nowSum - beforeSum / windows
        val daysNow = now.map { it.date }.distinct().size
        val daysBefore = before.sumOf { list -> list.map { it.date }.distinct().size }
        val frequency = if (split && daysBefore > 0 && daysNow > 0) {
            Math.multiplyExact(daysNow.toLong() * windows - daysBefore, beforeSum) / (daysBefore.toLong() * windows)
        } else {
            null
        }
        return ChangePart(
            kind,
            Money(contribution),
            frequency?.let(::Money),
            frequency?.let { Money(contribution - it) },
            daysNow,
            daysBefore,
            categoryId,
            routine,
            now,
        )
    }

    private fun sum(entries: List<SpendEntry>) = entries.sumOf { it.amount.minor }
}
