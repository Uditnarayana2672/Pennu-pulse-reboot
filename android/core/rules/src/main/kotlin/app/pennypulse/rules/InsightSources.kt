package app.pennypulse.rules

import app.pennypulse.domain.event.TxnDirection
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.money.MoneyFormatter
import app.pennypulse.domain.rules.PostLogHistory
import app.pennypulse.domain.rules.PostLogLimits
import app.pennypulse.domain.rules.PostLogReader
import java.time.temporal.ChronoUnit

// The insight catalogue (Post-Log Insights.md). Each is its own class with a usefulness score; the rule picks the best.
// Scores: pace 80, last month 75, firsts 70, repetition 60 plus the count, streak 60, no-spend days 40.

private const val PERCENT = 100L

/** Budget pace: how much of the limit is used against how much of the period has gone. Needs a limit and a few days of the period. */
class PaceInsight(private val reader: PostLogReader, private val history: PostLogHistory, private val limits: PostLogLimits) : InsightSource {
    override suspend fun candidate(ctx: PostLogContext): InsightCandidate? {
        val saved = ctx.saved
        if (saved.direction != TxnDirection.OUT || saved.categoryId == null) return null
        val use = reader.categoryUseAfterSave(saved.id)?.takeIf { it.limitMinor > 0 } ?: return null
        val period = history.period(saved.id) ?: return null
        val total = ChronoUnit.DAYS.between(period.startsOn, period.endsOn) + 1
        val elapsed = (ChronoUnit.DAYS.between(period.startsOn, ctx.today) + 1).coerceIn(1, total)
        val lim = limits.insights()
        if (elapsed < lim.paceMinElapsedDays) return null
        val gone = (elapsed * PERCENT / total).toInt()
        val used = (use.spentMinor * PERCENT / use.limitMinor).coerceAtMost(MAX_SHOWN_PERCENT).toInt()
        val situation = when {
            used > gone + lim.paceBandPercent -> "pace_over"
            used < gone - lim.paceBandPercent -> "pace_under"
            else -> "pace_on"
        }
        return InsightCandidate(
            InsightKind.PACE,
            situation,
            SCORE,
            mapOf(
                "category" to use.categoryName,
                "percent" to used.toString(),
                "elapsed" to gone.toString(),
            ),
        )
    }

    private companion object {
        const val SCORE = 80
        const val MAX_SHOWN_PERCENT = 999L
    }
}

/** The same point last month: spending in this category so far this period against the same number of days of the one before. */
class LastMonthInsight(private val history: PostLogHistory, private val limits: PostLogLimits) : InsightSource {
    override suspend fun candidate(ctx: PostLogContext): InsightCandidate? {
        val saved = ctx.saved
        val categoryId = saved.categoryId
        if (saved.direction != TxnDirection.OUT || categoryId == null) return null
        val period = history.period(saved.id) ?: return null
        val previousStart = period.previousStartsOn ?: return null
        val previousEnd = period.previousEndsOn ?: return null
        val sameDay = minOf(previousStart.plusDays(ChronoUnit.DAYS.between(period.startsOn, ctx.today)), previousEnd)
        val rows = history.entries(previousStart, ctx.today).filter { it.direction == TxnDirection.OUT && it.categoryId == categoryId }
        val now = rows.filter { it.occurredOn >= period.startsOn }.sumOf { it.amountMinor }
        val before = rows.filter { it.occurredOn in previousStart..sameDay }.sumOf { it.amountMinor }
        val difference = before - now
        if (before == 0L || Math.abs(difference) < limits.insights().lastMonthMinDifferenceMinor) return null
        val name = history.category(categoryId)?.name ?: return null
        val situation = if (difference > 0) "vs_last_month_less" else "vs_last_month_more"
        return InsightCandidate(
            InsightKind.VS_LAST_MONTH,
            situation,
            SCORE,
            mapOf(
                "amount" to MoneyFormatter.formatRounded(Money(Math.abs(difference))),
                "category" to name,
            ),
        )
    }

    private companion object {
        const val SCORE = 75
    }
}

/** Repetition: the Nth entry in a category within the last week. Not for essentials: "never judgmental about essentials". */
class RepetitionInsight(private val history: PostLogHistory, private val limits: PostLogLimits) : InsightSource {
    override suspend fun candidate(ctx: PostLogContext): InsightCandidate? {
        val saved = ctx.saved
        val categoryId = saved.categoryId
        if (saved.direction != TxnDirection.OUT || categoryId == null) return null
        val category = history.category(categoryId)?.takeIf { !it.essential } ?: return null
        val lim = limits.insights()
        val count = history.entries(ctx.today.minusDays(lim.repetitionDays - 1L), ctx.today).count {
            it.direction == TxnDirection.OUT &&
                it.categoryId == categoryId
        }
        if (count < lim.repetitionMinCount) return null
        return InsightCandidate(
            InsightKind.REPETITION,
            "repetition",
            BASE + minOf(count, MAX_BONUS),
            mapOf("count" to count.toString(), "category" to category.name, "days" to lim.repetitionDays.toString()),
        )
    }

    private companion object {
        const val BASE = 60
        const val MAX_BONUS = 10
    }
}

/** The streak of days logged, once it is worth saying. */
class StreakInsight(private val history: PostLogHistory, private val limits: PostLogLimits) : InsightSource {
    override suspend fun candidate(ctx: PostLogContext): InsightCandidate? {
        val days = history.streak()
        return if (days >= limits.insights().streakMinDays) InsightCandidate(InsightKind.STREAK, "streak", SCORE, mapOf("days" to days.toString())) else null
    }

    private companion object {
        const val SCORE = 60
    }
}

/** Firsts: the first entry of its kind (a category, expense or income) in this period, once the period has some history of its own. */
class FirstsInsight(private val history: PostLogHistory, private val limits: PostLogLimits) : InsightSource {
    override suspend fun candidate(ctx: PostLogContext): InsightCandidate? {
        val saved = ctx.saved
        val categoryId = saved.categoryId ?: return null
        if (saved.direction == TxnDirection.TRANSFER) return null
        val period = history.period(saved.id) ?: return null
        val rows = history.entries(period.startsOn, ctx.today)
        if (rows.count { it.direction == saved.direction && it.categoryId == categoryId } != 1) return null
        if (rows.size - 1 < limits.insights().firstMinOtherEntries) return null
        val name = history.category(categoryId)?.name ?: return null
        val situation = if (saved.direction == TxnDirection.OUT) "first_expense" else "first_income"
        return InsightCandidate(InsightKind.FIRST, situation, SCORE, mapOf("category" to name))
    }

    private companion object {
        const val SCORE = 70
    }
}

/** No-spend days this period, from the days the user confirmed as "no spend" (an unlogged day is not a no-spend day). */
class NoSpendInsight(private val history: PostLogHistory, private val limits: PostLogLimits) : InsightSource {
    override suspend fun candidate(ctx: PostLogContext): InsightCandidate? {
        val period = history.period(ctx.saved.id) ?: return null
        val count = history.noSpendDays(period.startsOn, ctx.today.minusDays(1))
        return if (count >=
            limits.insights().noSpendMinDays
        ) {
            InsightCandidate(InsightKind.NO_SPEND, "no_spend", SCORE, mapOf("count" to count.toString()))
        } else {
            null
        }
    }

    private companion object {
        const val SCORE = 40
    }
}
