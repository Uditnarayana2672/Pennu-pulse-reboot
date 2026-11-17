package app.pennypulse.rules

import app.pennypulse.domain.rules.AmountStat
import app.pennypulse.domain.rules.MistakeCheckLimits
import app.pennypulse.domain.rules.RuleLimits
import app.pennypulse.domain.rules.RuleStatsReader

/** What the check looks at: an expense about to be saved. */
data class CheckDraft(val amountMinor: Long, val categoryId: String, val note: String?)

/** [activeCategoryIds]: live, unarchived expense categories. A suggestion never points anywhere else (Mistake Check, edge cases). */
data class CheckContext(val activeCategoryIds: Set<String>)

enum class MistakeKind(val code: String) {
    CATEGORY_MISMATCH("A"),
    EXTRA_ZERO("B"),
    KEYWORD_OUTLIER("C"),
    CATEGORY_OUTLIER("D"),
}

sealed interface CheckOutcome {
    data object LooksFine : CheckOutcome

    /**
     * One combined fix (LLD 06 §3). [amountMinor] and [categoryId] are what the fix saves (either may equal the draft's). [usualMinor]
     * is the median the amount was compared with and [keyword] the note word behind it, both null when not about the amount or the
     * keyword. [patternKeys] are stored if the user answers "It's right", so the same pattern is never flagged again.
     */
    data class Suggest(
        val amountMinor: Long,
        val categoryId: String,
        val usualMinor: Long?,
        val keyword: String?,
        val kinds: Set<MistakeKind>,
        val patternKeys: List<String>,
    ) : CheckOutcome
}

/** Runs before a save (LLD 06 §2). Never blocks: the caller always lets the user save as it is. */
interface PreSaveCheck {
    suspend fun check(draft: CheckDraft, ctx: CheckContext): CheckOutcome
}

/**
 * The mistake check (LLD 06 §3, Mistake Check.md, PP-D67). Checks A-D on the user's own history, a scorer, the suppression lookup,
 * then one combined suggestion. No model (PP-D61). Every read is an indexed lookup, so it stays well under 50 ms.
 *
 * Scorer: A, B and D are strong, C is medium; one strong check or two that agree flag the entry. D fires only on extreme amounts
 * whose ÷10 or ÷100 lands on the category's usual amount, so it always carries a one-tap fix (the comp's "Fix it · I typed an extra
 * zero"). A note with several known items skips the amount checks (Mistake Check.md, edge cases).
 */
class MistakeCheck(private val stats: RuleStatsReader, private val limits: RuleLimits) : PreSaveCheck {
    private data class Finding(
        val kind: MistakeKind,
        val patternKey: String,
        val amountMinor: Long? = null,
        val categoryId: String? = null,
        val keyword: String? = null,
    )

    override suspend fun check(draft: CheckDraft, ctx: CheckContext): CheckOutcome {
        if (draft.amountMinor <= 0) return CheckOutcome.LooksFine
        val l = limits.mistakeCheck()
        val keywords = NoteTokenizer.tokenize(draft.note).keywords
        val findings = mutableListOf<Finding>()
        var usual: Long? = null
        var amountKeyword: String? = null

        categoryMismatch(draft, ctx, keywords, l)?.let { findings += it }

        val amountStats = stats.keywordAmounts(keywords).filter { it.stat.count >= minOf(l.extraZeroMinEntries, l.keywordOutlierMinEntries) }
        if (amountStats.size == 1) {
            val (keyword, stat) = amountStats.single().let { it.keyword to it.stat }
            val band = band(draft.amountMinor)
            if (stat.count >= l.extraZeroMinEntries && far(draft.amountMinor, stat, l)) {
                extraZeroFix(draft.amountMinor, stat.medianMinor, l)?.let { fixed ->
                    findings += Finding(MistakeKind.EXTRA_ZERO, "B|$keyword|$band", amountMinor = fixed)
                }
            }
            if (stat.count >= l.keywordOutlierMinEntries && far(draft.amountMinor, stat, l)) {
                findings += Finding(MistakeKind.KEYWORD_OUTLIER, "C|$keyword|$band")
            }
            if (findings.any { it.kind == MistakeKind.EXTRA_ZERO || it.kind == MistakeKind.KEYWORD_OUTLIER }) {
                usual = stat.medianMinor
                amountKeyword = keyword
            }
        }

        // D only when the note says nothing about the price: no note, or no word of it with enough history.
        if (amountStats.isEmpty()) {
            stats.categoryAmount(draft.categoryId)?.takeIf { it.count >= l.categoryOutlierMinEntries }?.let { stat ->
                val extreme = draft.amountMinor >= stat.medianMinor * l.categoryOutlierTimes && far(draft.amountMinor, stat, l)
                val fixed = if (extreme) extraZeroFix(draft.amountMinor, stat.medianMinor, l) else null
                if (fixed != null) {
                    findings += Finding(MistakeKind.CATEGORY_OUTLIER, "D|${draft.categoryId}|${band(draft.amountMinor)}", amountMinor = fixed)
                    usual = stat.medianMinor
                }
            }
        }

        if (findings.isEmpty()) return CheckOutcome.LooksFine
        val suppressed = stats.suppressed(findings.map { it.patternKey })
        val kept = findings.filterNot { it.patternKey in suppressed }
        if (kept.sumOf { STRENGTH.getValue(it.kind) } < FLAG_AT) return CheckOutcome.LooksFine

        val amount = kept.firstNotNullOfOrNull { it.amountMinor } ?: draft.amountMinor
        val category = kept.firstNotNullOfOrNull { it.categoryId } ?: draft.categoryId
        // A medium check that agrees adds to the reasons but never fixes anything on its own.
        if (amount == draft.amountMinor && category == draft.categoryId) return CheckOutcome.LooksFine
        val aboutAmount = amount != draft.amountMinor || kept.any { it.kind == MistakeKind.KEYWORD_OUTLIER }
        return CheckOutcome.Suggest(
            amountMinor = amount,
            categoryId = category,
            usualMinor = usual.takeIf { aboutAmount },
            keyword = amountKeyword.takeIf { aboutAmount } ?: kept.firstNotNullOfOrNull { it.keyword },
            kinds = kept.map { it.kind }.toSet(),
            patternKeys = kept.map { it.patternKey },
        )
    }

    /** A: a note word this user put in one other (live) category in at least the share of at least the minimum entries. */
    private suspend fun categoryMismatch(draft: CheckDraft, ctx: CheckContext, keywords: List<String>, l: MistakeCheckLimits): Finding? =
        stats.keywordCategories(keywords).groupBy { it.keyword }.mapNotNull { (keyword, rows) ->
            val total = rows.sumOf { it.count }
            val top = rows.maxWith(compareBy({ it.count }, { it.lastSeenAt }))
            val wins = total >= l.categoryMinEntries &&
                top.categoryId != draft.categoryId &&
                top.categoryId in ctx.activeCategoryIds &&
                top.count * PERCENT >= l.categorySharePercent * total
            if (wins) Triple(keyword, top.categoryId, top.count) else null
        }.sortedWith(compareByDescending<Triple<String, String, Int>> { it.third }.thenBy { it.first }).firstOrNull()?.let { (keyword, categoryId) ->
            Finding(MistakeKind.CATEGORY_MISMATCH, "A|$keyword|${draft.categoryId}", categoryId = categoryId, keyword = keyword)
        }

    /** More than the allowed number of spreads from the median. A spread of nothing is floored at a tenth of the median. */
    private fun far(amount: Long, stat: AmountStat, l: MistakeCheckLimits): Boolean {
        val spread = maxOf(stat.spreadMinor, stat.medianMinor / TENTH, 1L)
        return Math.abs(amount - stat.medianMinor) > spread * l.outlierSpreads
    }

    /** B / D: the amount with one or two zeros fewer, if that lands within the tolerance of [median]. */
    private fun extraZeroFix(amount: Long, median: Long, l: MistakeCheckLimits): Long? =
        listOf(TEN, HUNDRED).filter { amount % it == 0L }.map { amount / it }
            .firstOrNull { fixed -> median > 0 && Math.abs(fixed - median) * PERCENT <= l.extraZeroTolerancePercent * median }

    /** The amount's order of magnitude, so "It's right" for ₹400 of eggs does not also silence ₹4,000. */
    private fun band(amount: Long): Int = amount.toString().length

    private companion object {
        const val PERCENT = 100L
        const val TEN = 10L
        const val HUNDRED = 100L
        const val TENTH = 10L
        const val FLAG_AT = 2
        val STRENGTH = mapOf(
            MistakeKind.CATEGORY_MISMATCH to 2,
            MistakeKind.EXTRA_ZERO to 2,
            MistakeKind.KEYWORD_OUTLIER to 1,
            MistakeKind.CATEGORY_OUTLIER to 2,
        )
    }
}
