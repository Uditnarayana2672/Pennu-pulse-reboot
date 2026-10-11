package app.pennypulse.domain.model

/** The five buckets of the deployed schema (ADR-05). EXCLUDED exists but can never be budgeted. */
enum class Bucket {
    NEEDS,
    WANTS,
    FUTURE,
    DEBT,
    EXCLUDED,
    ;

    val isBudgetable: Boolean get() = this != EXCLUDED

    companion object {
        /** Offered in the Phase 1 pickers (S-G-3). */
        val userSelectable: List<Bucket> = listOf(NEEDS, WANTS, FUTURE, DEBT)

        fun parse(value: String): Bucket = valueOf(value.uppercase())
    }
}

enum class Direction { IN, OUT, TRANSFER }

enum class CategoryKind { EXPENSE, INCOME }

/** Percent split of a period's income across the four user-facing buckets. Must total exactly 100. */
data class BucketPercentages(val needs: Int, val wants: Int, val future: Int, val debt: Int) {
    val total: Int get() = needs + wants + future + debt
    val isValid: Boolean get() = total == 100 && listOf(needs, wants, future, debt).all { it in 0..100 }

    operator fun get(bucket: Bucket): Int =
        when (bucket) {
            Bucket.NEEDS -> needs
            Bucket.WANTS -> wants
            Bucket.FUTURE -> future
            Bucket.DEBT -> debt
            Bucket.EXCLUDED -> 0
        }

    companion object {
        val DEFAULT = BucketPercentages(50, 30, 20, 0)

        /** Used when any DEBT category is chosen at onboarding (S-ON-4). */
        val WITH_DEBT = BucketPercentages(40, 30, 20, 10)
    }
}
