package app.pennypulse.domain

import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

val IST: ZoneId = ZoneId.of("Asia/Kolkata")

fun clockAt(
    date: String,
    time: String = "12:00:00",
    zone: ZoneId = IST,
): Clock =
    Clock.fixed(
        LocalDate
            .parse(date)
            .atTime(java.time.LocalTime.parse(time))
            .atZone(zone)
            .toInstant(),
        zone,
    )

fun d(s: String): LocalDate = LocalDate.parse(s)

/** The comp's seed scenario (Penny_Pulse.html, `AS_OF = 2026-08-11`). All figures in minor units. */
object Seed {
    val asOf: LocalDate = d("2026-08-11")
    val p0 = PeriodSpan("p0", d("2026-06-28"), d("2026-07-27"))
    val p1 = PeriodSpan("p1", d("2026-07-28"), d("2026-08-27"))
    val income = Money(2_625_000)

    data class Cat(val key: String, val bucket: Bucket, val flex: Int, val share: Int)

    /** The ten seeded expense categories in catalogue order. */
    val cats =
        listOf(
            Cat("food", Bucket.WANTS, 4, 40),
            Cat("groceries", Bucket.NEEDS, 3, 22),
            Cat("transport", Bucket.NEEDS, 3, 12),
            Cat("rent", Bucket.NEEDS, 1, 45),
            Cat("bills", Bucket.NEEDS, 2, 9),
            Cat("health", Bucket.NEEDS, 2, 6),
            Cat("personal", Bucket.NEEDS, 3, 4),
            Cat("shopping", Bucket.WANTS, 4, 30),
            Cat("entertainment", Bucket.WANTS, 5, 30),
            Cat("other", Bucket.NEEDS, 3, 2),
        )

    val limits: Map<String, Long> =
        mapOf(
            "rent" to 590625,
            "groceries" to 288750,
            "transport" to 157500,
            "bills" to 118125,
            "health" to 78750,
            "personal" to 52500,
            "other" to 26250,
            "food" to 315000,
            "shopping" to 236250,
            "entertainment" to 236250,
        )

    /** T1: (day offset from 2026-07-28, category key, rupees). The salary row is income and never spend. */
    val t1: List<Triple<Int, String, Long>> =
        listOf(
            Triple(0, "salary", 26250),
            Triple(0, "rent", 5900),
            Triple(0, "groceries", 1240),
            Triple(1, "food", 260),
            Triple(1, "transport", 60),
            Triple(2, "food", 180),
            Triple(2, "bills", 1180),
            Triple(3, "shopping", 899),
            Triple(3, "food", 320),
            Triple(4, "transport", 145),
            Triple(5, "food", 240),
            Triple(5, "entertainment", 700),
            Triple(6, "groceries", 860),
            Triple(6, "personal", 320),
            Triple(7, "health", 450),
            Triple(7, "food", 150),
            Triple(8, "food", 410),
            Triple(8, "transport", 90),
            Triple(9, "entertainment", 499),
            Triple(9, "food", 220),
            Triple(10, "groceries", 1120),
            Triple(11, "food", 260),
            Triple(11, "shopping", 1450),
            Triple(12, "transport", 120),
            Triple(12, "food", 300),
            Triple(13, "food", 190),
            Triple(13, "personal", 260),
        )

    fun spentByCategory(): Map<String, Money> =
        t1.filter { it.second != "salary" }.groupBy { it.second }.mapValues { (_, v) -> Money.rupees(v.sumOf { it.third }) }

    /** Creation dates of the manual transactions (the comp creates each on its occurred date). */
    fun createdDates(): Set<LocalDate> = t1.map { p1.startsOn.plusDays(it.first.toLong()) }.toSet()
}
