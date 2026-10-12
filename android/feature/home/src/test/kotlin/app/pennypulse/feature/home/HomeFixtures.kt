package app.pennypulse.feature.home

import app.pennypulse.core.data.home.Reminder
import app.pennypulse.domain.home.HomeBuilder
import app.pennypulse.domain.home.HomeLimit
import app.pennypulse.domain.home.HomeModel
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.streak.StreakCalculator
import app.pennypulse.domain.streak.StreakEvaluation
import app.pennypulse.domain.streak.StreakSnapshot
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The comp's seed scenario (Penny_Pulse.html, AS_OF 2026-08-11), copied from core/domain's test Fixtures.kt.
 * Limits and spend in minor units. Time is always a fixed Clock at noon IST, never real time.
 */
object HomeFixtures {
    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    val period = PeriodSpan("p1", LocalDate.parse("2026-07-28"), LocalDate.parse("2026-08-27"))
    val asOf: LocalDate = LocalDate.parse("2026-08-11")

    private data class Seed(val id: String, val name: String, val bucket: Bucket, val flex: Int, val limit: Long, val spent: Long)

    private val seed = listOf(
        Seed("food", "Food", Bucket.WANTS, 4, 315_000, 253_000),
        Seed("groceries", "Groceries", Bucket.NEEDS, 3, 288_750, 322_000),
        Seed("transport", "Transport", Bucket.NEEDS, 3, 157_500, 120_000),
        Seed("rent", "Rent & Housing", Bucket.NEEDS, 1, 590_625, 590_000),
        Seed("bills", "Bills & Utilities", Bucket.NEEDS, 2, 118_125, 118_000),
        Seed("health", "Health", Bucket.NEEDS, 2, 78_750, 45_000),
        Seed("personal", "Personal Care", Bucket.NEEDS, 3, 52_500, 30_000),
        Seed("shopping", "Shopping", Bucket.WANTS, 4, 236_250, 179_400),
        Seed("entertainment", "Entertainment", Bucket.WANTS, 5, 236_250, 119_900),
        Seed("other", "Other", Bucket.NEEDS, 3, 26_250, 5_000),
    )

    fun clockAt(date: LocalDate): Clock = Clock.fixed(date.atTime(LocalTime.NOON).atZone(zone).toInstant(), zone)

    fun streak(today: LocalDate, logged: Set<LocalDate>): StreakSnapshot =
        (StreakCalculator(clockAt(today)).evaluate(logged, today = today) as StreakEvaluation.Evaluated).snapshot

    /** Every day from the period start through [through], inclusive. */
    fun days(through: LocalDate, from: LocalDate = period.startsOn): Set<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(through) }.toSet()

    private fun limits(spent: Boolean) = seed.map {
        HomeLimit(it.id, it.name, "tabler:receipt", it.bucket, it.flex, Money(it.limit), Money(if (spent) it.spent else 0L))
    }

    private fun model(today: LocalDate, limits: List<HomeLimit>, logged: Set<LocalDate>): HomeModel =
        HomeBuilder.build(period, today, limits, Money(limits.sumOf { it.spent.minor }), streak(today, logged))

    /** Ready, over budget, nothing logged yet today, logged every day before: a 14-day streak. */
    fun ready(): HomeModel = model(asOf, limits(spent = true), days(asOf.minusDays(1)))

    /** Ready, but yesterday (10 Aug) was missed: the catch-up is offered and a freeze covered the day. */
    fun missedYesterday(): HomeModel = model(asOf, limits(spent = true), days(asOf.minusDays(2)))

    fun noBudget(): HomeModel = model(asOf, emptyList(), emptySet())

    fun noTransactions(): HomeModel = model(asOf, limits(spent = false), emptySet())

    /** Day 3 of 31 (30 Jul): two days short of the five the forecast needs. */
    fun insufficientData(): HomeModel {
        val today = LocalDate.parse("2026-07-30")
        return model(today, limits(spent = true), days(today.minusDays(1)))
    }

    /** One flexible ₹3,100 limit with ₹1 spent on 26 Aug (day 30, 2 left): ₹1,549.50/day uncapped against a ₹150 cap. */
    fun capped(): HomeModel {
        val today = LocalDate.parse("2026-08-26")
        val one = listOf(HomeLimit("food", "Food", "tabler:receipt", Bucket.WANTS, 4, Money(310_000), Money(100)))
        return model(today, one, days(today.minusDays(1)))
    }

    val reminder = Reminder("8:30 pm", "After dinner, I log what I spent")

    fun state(model: HomeModel = ready(), sheet: HomeSheet? = null, today: LocalDate = asOf, reminder: Reminder = this.reminder) =
        HomeUiState(model = model, reminder = reminder, sheet = sheet, today = today)
}
