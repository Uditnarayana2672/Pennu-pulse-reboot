package app.pennypulse.domain.budget

import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.model.BucketPercentages
import app.pennypulse.domain.money.Money

/** A template the user chose at onboarding, with its share inside its bucket. */
data class AllocationInput(val key: String, val name: String, val bucket: Bucket, val sharePct: Int)

data class AllocationRow(val key: String, val name: String, val bucket: Bucket, val limit: Money)

data class AllocationPlan(val percentages: BucketPercentages, val rows: List<AllocationRow>, val allocated: Money, val unallocated: Money)

/** Onboarding preview maths (S-ON-4, C-04, C-05). */
object BucketAllocator {
    private val order = listOf(Bucket.NEEDS, Bucket.WANTS, Bucket.FUTURE, Bucket.DEBT)

    fun percentagesFor(selected: List<AllocationInput>): BucketPercentages =
        if (selected.any { it.bucket == Bucket.DEBT }) BucketPercentages.WITH_DEBT else BucketPercentages.DEFAULT

    fun allocate(
        income: Money,
        selected: List<AllocationInput>,
        pct: BucketPercentages = percentagesFor(selected),
    ): AllocationPlan {
        val rows = ArrayList<AllocationRow>()
        for (bucket in order) {
            val target = Math.floorDiv(income.minor * pct[bucket], 100L)
            val inBucket = selected.filter { it.bucket == bucket }
            val shareSum = inBucket.sumOf { it.sharePct }
            // C-05: an empty bucket's target stays unallocated and is not redistributed.
            if (inBucket.isEmpty() || shareSum == 0) continue
            rows += largestRemainder(target, inBucket, shareSum)
        }
        val allocated = Money(rows.sumOf { it.limit.minor })
        return AllocationPlan(pct, rows, allocated, income - allocated)
    }

    // C-04: floor each part, then hand the leftover paise to the largest remainders, so the parts sum exactly.
    private fun largestRemainder(
        target: Long,
        inputs: List<AllocationInput>,
        shareSum: Int,
    ): List<AllocationRow> {
        class Part(val input: AllocationInput, var value: Long, val remainder: Long)
        val parts =
            inputs.map {
                val scaled = target * it.sharePct
                Part(it, scaled / shareSum, scaled % shareSum)
            }
        var left = target - parts.sumOf { it.value }
        // sortedByDescending is stable: ties keep catalogue order, as the comp's stable sort does.
        for (p in parts.sortedByDescending { it.remainder }) {
            if (left > 0) {
                p.value++
                left--
            }
        }
        return parts.map { AllocationRow(it.input.key, it.input.name, it.input.bucket, Money(it.value)) }
    }
}
