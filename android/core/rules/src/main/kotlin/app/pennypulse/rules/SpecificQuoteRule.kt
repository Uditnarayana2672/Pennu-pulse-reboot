package app.pennypulse.rules

import app.pennypulse.domain.content.ContentHistory
import app.pennypulse.domain.content.ContentItem
import app.pennypulse.domain.content.ContentLanguage
import app.pennypulse.domain.content.ContentSource
import app.pennypulse.domain.content.ContentTone
import app.pennypulse.domain.content.ContentType
import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.rules.AfterLogPreferences
import app.pennypulse.domain.rules.BudgetWarningLimits
import app.pennypulse.domain.rules.PostLogHistory
import app.pennypulse.domain.rules.PostLogLimits
import app.pennypulse.domain.rules.PostLogReader
import app.pennypulse.domain.rules.QuoteLimits
import app.pennypulse.domain.rules.QuoteMode
import app.pennypulse.domain.rules.RuleStatsReader
import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.flow.first

/**
 * The specific quote (Quote Engine.md, LLD 06 §5, PP-D29, PP-D61). Rules on the phone, no model: it looks for the first situation, top
 * to bottom, that fits this save and has a quote left to show.
 *
 * Situations: essential or sensitive spending; a budget already past its first warning line; a big purchase (more than the limit's
 * times the category's usual); repeated small spending in a category; income; a streak milestone. Investing transfers are left out for
 * now because transfers get nothing (S4-C9), and the default situation never fills the slot. A situation with nothing left to show
 * (all shown in the last 30 days, or filtered out) falls through to the next one.
 *
 * Guardrails: at most one quote per session; never cautionary on an essential category, never two cautionary in a row; "Encouraging
 * only" keeps encouraging and celebratory lines; "Off" shows none. Rotation shows the least recently shown, with no repeat inside the
 * no-repeat window, and ties are broken by id and date so the pick is deterministic. "Essential" is bucket NEEDS or flexibility 1, and a
 * category that is unknown counts as essential (FC-40). "Vs usual" situations wait for enough history (new users).
 */
class SpecificQuoteRule(
    private val prefs: AfterLogPreferences,
    private val limits: PostLogLimits,
    private val warnings: BudgetWarningLimits,
    private val content: ContentSource,
    private val language: ContentLanguage,
    private val shown: ContentHistory,
    private val history: PostLogHistory,
    private val stats: RuleStatsReader,
    private val reader: PostLogReader,
    private val sessions: SessionTracker,
    private val clock: Clock,
) : PostLogRule {
    override val priority = PRIORITY
    override val featureKey = FeatureKeys.QUOTES

    private class Match(val situation: String, val why: PostLogWhy)

    /** What every situation needs to know about this save. */
    private class Frame(
        val ctx: PostLogContext,
        val categoryId: String,
        val categoryName: String,
        val essential: Boolean,
        val out: Boolean,
        val limits: QuoteLimits,
    )

    override suspend fun evaluate(ctx: PostLogContext): PostLogCard? {
        if (ctx.session.quoteShown) return null
        val mode = prefs.prefs.first().quotes
        val saved = ctx.saved
        val categoryId = saved.categoryId
        if (mode == QuoteMode.OFF || categoryId == null || saved.direction == TxnDirection.TRANSFER) return null
        val out = saved.direction == TxnDirection.OUT
        val category = history.category(categoryId)
        val frame = Frame(ctx, categoryId, category?.name.orEmpty(), essential = out && (category?.essential ?: true), out, limits.quotes())
        val quotes = content.items().filter { it.type == ContentType.QUOTE }
        val lastShown = shown.lastShown(ContentType.QUOTE)
        val allowed = allowedTones(mode, frame.essential, quotes, lastShown)
        val now = Instant.now(clock)
        // The first situation that fits AND still has a quote to show wins; one that is used up falls through to the next.
        return situations.firstNotNullOfOrNull { matcher ->
            matcher(frame)?.let { match ->
                val fitting = quotes.filter { match.situation in it.situations && it.tone in allowed }
                ContentRotation.inLanguage(language.code(), fitting) { ContentRotation.pick(it, lastShown, now, ctx.today, frame.limits.noRepeatDays) }
                    ?.let { item -> show(item, match, now) }
            }
        }
    }

    private suspend fun show(item: ContentItem, match: Match, now: Instant): PostLogCard {
        shown.record(item.id, ContentType.QUOTE, now)
        sessions.markQuoteShown()
        return PostLogCard.Quote(item.id, item.body, item.source, match.why)
    }

    /** The situations, in the order Quote Engine.md checks them (investing is left out, S4-C9; the default never fills the slot). */
    private val situations: List<suspend (Frame) -> Match?> = listOf(
        { f -> essential(f) },
        { f -> budgetState(f) },
        { f -> bigPurchase(f) },
        { f -> repeatedSmall(f) },
        { f -> income(f) },
        { f -> milestone(f) },
    )

    private fun essential(f: Frame): Match? = if (f.essential) Match(ESSENTIAL, PostLogWhy.EssentialSpend(f.categoryName)) else null

    /** The category is already past the first warning line (80 by default). The crossing itself belongs to the warning, which wins the slot. */
    private suspend fun budgetState(f: Frame): Match? {
        if (!f.out) return null
        val use = reader.categoryUseAfterSave(f.ctx.saved.id)?.takeIf { it.limitMinor > 0 } ?: return null
        val line = warnings.thresholds().minOrNull() ?: return null
        val percent = use.spentMinor * PERCENT / use.limitMinor
        return if (percent >= line) Match(BUDGET_CROSSED, PostLogWhy.BudgetState(use.categoryName, percent.toInt())) else null
    }

    private suspend fun bigPurchase(f: Frame): Match? {
        if (!f.out) return null
        val usual = usual(f) ?: return null
        val amount = f.ctx.saved.amountMinor
        return if (amount > usual * f.limits.bigPurchaseTimes) Match(BIG_PURCHASE, PostLogWhy.BigPurchase(f.categoryName, (amount / usual).toInt())) else null
    }

    private suspend fun repeatedSmall(f: Frame): Match? {
        if (!f.out || f.essential) return null
        val usual = usual(f) ?: return null
        val small = usual * f.limits.smallMaxPercentOfUsual / PERCENT
        if (f.ctx.saved.amountMinor > small) return null
        val from = f.ctx.today.minusDays(f.limits.repeatDays - 1L)
        val count = history.entries(from, f.ctx.today).count { it.direction == TxnDirection.OUT && it.categoryId == f.categoryId && it.amountMinor <= small }
        return if (count >= f.limits.repeatCount) Match(SMALL_LEAKS, PostLogWhy.RepeatedSmall(f.categoryName, count, f.limits.repeatDays)) else null
    }

    private fun income(f: Frame): Match? = if (f.ctx.saved.direction == TxnDirection.IN) Match(INCOME, PostLogWhy.Income) else null

    private suspend fun milestone(f: Frame): Match? {
        val days = history.streak()
        return if (days in f.limits.streakMilestones) Match(MILESTONE, PostLogWhy.StreakMilestone(days)) else null
    }

    /** The category's usual (median) amount once it has enough entries to mean something, else null. */
    private suspend fun usual(
        f: Frame,
    ): Long? = stats.categoryAmount(f.categoryId)?.takeIf { it.count >= f.limits.minHistoryEntries && it.medianMinor > 0 }?.medianMinor

    /** Positive tones are always fine; the rest depend on the setting, the category and the last quote shown. */
    private fun allowedTones(mode: QuoteMode, essential: Boolean, quotes: List<ContentItem>, lastShown: Map<String, Instant>): Set<ContentTone> {
        var allowed: Set<ContentTone> = if (mode == QuoteMode.ON && !essential) ContentTone.entries.toSet() else POSITIVE
        val lastId = lastShown.maxByOrNull { it.value }?.key
        if (quotes.firstOrNull { it.id == lastId }?.tone == ContentTone.CAUTIONARY) allowed = allowed - ContentTone.CAUTIONARY
        return allowed
    }

    companion object {
        const val PRIORITY = 20
        const val ESSENTIAL = "essential"
        const val BUDGET_CROSSED = "budget_crossed"
        const val BIG_PURCHASE = "big_purchase"
        const val SMALL_LEAKS = "small_leaks"
        const val INCOME = "income"
        const val MILESTONE = "milestone"
        private const val PERCENT = 100L
        private val POSITIVE = setOf(ContentTone.ENCOURAGING, ContentTone.CELEBRATORY)
    }
}
