package app.pennypulse.feature.records

import app.pennypulse.core.data.budget.RecordsData
import app.pennypulse.core.ui.preview.DevData
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.budget.RecordsBoard
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import java.time.Instant
import java.time.LocalDate

/** The comp's seed transactions (T1) on 2026-08-11, for previews and screenshot tests only. */
object RecordsFixtures {
    val period = PeriodSpan("p1", LocalDate.parse("2026-07-28"), LocalDate.parse("2026-08-27"))
    val today: LocalDate = LocalDate.parse("2026-08-11")

    private val t1 = listOf(
        Triple(0, "salary", 26250L), Triple(0, "rent_housing", 5900L), Triple(0, "groceries", 1240L), Triple(1, "food", 260L), Triple(1, "transport", 60L),
        Triple(2, "food", 180L), Triple(2, "bills", 1180L), Triple(3, "shopping", 899L), Triple(3, "food", 320L), Triple(4, "transport", 145L),
        Triple(5, "food", 240L), Triple(5, "entertainment", 700L), Triple(6, "groceries", 860L), Triple(6, "personal_care", 320L), Triple(7, "health", 450L),
        Triple(7, "food", 150L), Triple(8, "food", 410L), Triple(8, "transport", 90L), Triple(9, "entertainment", 499L), Triple(9, "food", 220L),
        Triple(10, "groceries", 1120L), Triple(11, "food", 260L), Triple(11, "shopping", 1450L), Triple(12, "transport", 120L), Triple(12, "food", 300L),
        Triple(13, "food", 190L), Triple(13, "personal_care", 260L),
    )

    private val details = mapOf(
        25 to ("Rasoi Kitchen" to "impulse"),
        26 to ("Bombay Shaving" to null),
        23 to ("Uber" to null),
        24 to ("Rasoi Kitchen" to "planned"),
        21 to ("Rasoi Kitchen" to "social"),
        22 to ("Myntra" to "impulse"),
        20 to ("DMart" to null),
    )

    val txns: List<RecordTxn> = t1.mapIndexed { i, (offset, key, rupees) ->
        val template = DevData.templates.first { it.key == key }
        val day = period.startsOn.plusDays(offset.toLong())
        val stamp = Instant.parse("${day}T12:${(59 - i).toString().padStart(2, '0')}:00Z") // later array position = entered earlier
        val income = key == "salary"
        RecordTxn(
            id = "t$i", direction = if (income) "in" else "out", transferRole = null, amount = Money.rupees(rupees), occurredOn = day, occurredAt = stamp,
            createdOn = day, createdAt = stamp, source = "manual", isExcluded = false, categoryId = key, categoryName = template.name,
            categoryIcon = template.icon,
            bucket = template.bucket?.name, note = details[i]?.first, accountId = if (i % 3 == 0) "hdfc" else null,
            accountName = if (i % 3 == 0) "HDFC" else null,
            peerAccountName = null, version = 1,
        )
    }

    fun data(txns: List<RecordTxn> = this.txns) = RecordsData("p1", period, hasPrevious = true, hasNext = true, model = RecordsBoard.build(period, today, txns))

    val transfer = listOf(
        RecordTxn(
            "tr", "transfer", "from",
            Money.rupees(
                500,
            ),
            today, Instant.parse("2026-08-11T12:40:00Z"), today, Instant.parse("2026-08-11T12:40:00Z"), "transfer", true,
            null, null, null, null, null, "hdfc", "HDFC", "Cash", 1,
        ),
        RecordTxn(
            "tr2", "transfer", "to",
            Money.rupees(
                500,
            ),
            today, Instant.parse("2026-08-11T12:40:00Z"), today, Instant.parse("2026-08-11T12:40:00Z"), "transfer", true,
            null, null, null, null, null, "cash", "Cash", "HDFC", 1,
        ),
    )
}
