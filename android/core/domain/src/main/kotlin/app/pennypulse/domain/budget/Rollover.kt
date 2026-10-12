package app.pennypulse.domain.budget

import app.pennypulse.domain.money.Money

/** `budget_limit.rollover` (ADR-04): three stored values, the UI offers the first two. */
enum class RolloverMode(val stored: String) {
    NONE("none"),
    CARRY("carry"),
    CARRY_CAPPED("carry_capped"),
    ;

    companion object {
        fun parse(value: String): RolloverMode = entries.first { it.stored == value }
    }
}

object Rollover {
    /**
     * S-BU-11: what a limit hands to the NEXT period. [effective] is the closing period's limit plus what it carried in.
     * Negative remainders never carry; `carry_capped` is bounded by its cap.
     */
    fun carriedIn(mode: RolloverMode, cap: Money?, effective: Money, spent: Money): Money {
        val remaining = (effective - spent).coerceAtLeast(Money.ZERO)
        return when (mode) {
            RolloverMode.NONE -> Money.ZERO
            RolloverMode.CARRY -> remaining
            RolloverMode.CARRY_CAPPED -> minOf(remaining, requireNotNull(cap) { "carry_capped needs a cap" })
        }
    }
}

/** S-BU-3: four bucket percentages in 5% steps that must total exactly 100 (`BUCKET_PERCENTAGES_INVALID`). */
object IncomeSplit {
    const val STEP = 5

    fun isValid(p: app.pennypulse.domain.model.BucketPercentages): Boolean =
        p.isValid && listOf(p.needs, p.wants, p.future, p.debt).all { it % STEP == 0 }

    /** Moves one bucket by [delta] steps, never below 0 or above 100. */
    fun step(p: app.pennypulse.domain.model.BucketPercentages, bucket: app.pennypulse.domain.model.Bucket, steps: Int):
        app.pennypulse.domain.model.BucketPercentages {
        fun adj(v: Int) = (v + steps * STEP).coerceIn(0, 100)
        return when (bucket) {
            app.pennypulse.domain.model.Bucket.NEEDS -> p.copy(needs = adj(p.needs))
            app.pennypulse.domain.model.Bucket.WANTS -> p.copy(wants = adj(p.wants))
            app.pennypulse.domain.model.Bucket.FUTURE -> p.copy(future = adj(p.future))
            app.pennypulse.domain.model.Bucket.DEBT -> p.copy(debt = adj(p.debt))
            app.pennypulse.domain.model.Bucket.EXCLUDED -> p
        }
    }
}
