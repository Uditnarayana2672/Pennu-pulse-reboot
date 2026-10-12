package app.pennypulse.feature.records

import app.pennypulse.core.data.records.EditChoice
import app.pennypulse.core.data.records.EditChoices
import app.pennypulse.core.data.records.RecordsData
import app.pennypulse.core.data.records.TxnDetail
import app.pennypulse.domain.model.Bucket
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.records.RecordTxn
import app.pennypulse.domain.records.RecordsBuilder
import app.pennypulse.domain.records.TxnDirection
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The comp's seed scenario (Penny_Pulse.html, AS_OF 2026-08-11), copied from core/domain's test Fixtures.kt, plus three rows
 * dated today: a ₹120 food expense, a ₹2,000 HDFC → Cash transfer (both legs) and, optionally, a row whose category is gone.
 * Never real time: [today] is fixed and the zone is Asia/Kolkata.
 */
object RecordsFixtures {
    val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    val period = PeriodSpan("p1", LocalDate.parse("2026-07-28"), LocalDate.parse("2026-08-27"))
    val today: LocalDate = LocalDate.parse("2026-08-11")

    private val names = mapOf(
        "salary" to "Salary", "rent" to "Rent & Housing", "groceries" to "Groceries", "food" to "Food", "transport" to "Transport",
        "bills" to "Bills & Utilities", "shopping" to "Shopping", "entertainment" to "Entertainment", "personal" to "Personal Care",
        "health" to "Health",
    )

    /** (day offset from 2026-07-28, category key, rupees). The salary row is income. */
    private val t1: List<Triple<Int, String, Long>> = listOf(
        Triple(0, "salary", 26250), Triple(0, "rent", 5900), Triple(0, "groceries", 1240), Triple(1, "food", 260), Triple(1, "transport", 60),
        Triple(2, "food", 180), Triple(2, "bills", 1180), Triple(3, "shopping", 899), Triple(3, "food", 320), Triple(4, "transport", 145),
        Triple(5, "food", 240), Triple(5, "entertainment", 700), Triple(6, "groceries", 860), Triple(6, "personal", 320), Triple(7, "health", 450),
        Triple(7, "food", 150), Triple(8, "food", 410), Triple(8, "transport", 90), Triple(9, "entertainment", 499), Triple(9, "food", 220),
        Triple(10, "groceries", 1120), Triple(11, "food", 260), Triple(11, "shopping", 1450), Triple(12, "transport", 120), Triple(12, "food", 300),
        Triple(13, "food", 190), Triple(13, "personal", 260),
    )

    private fun txn(
        id: String,
        direction: TxnDirection,
        rupees: Long,
        on: LocalDate,
        at: String,
        categoryId: String?,
        categoryName: String?,
        merchant: String? = null,
        why: String? = null,
        note: String? = null,
        account: String? = "HDFC",
        role: String? = null,
        peer: String? = null,
    ) = RecordTxn(
        id = id, direction = direction, amount = Money.rupees(rupees), occurredOn = on, createdOn = on, createdAt = "${on}T$at",
        source = "manual", isExcluded = direction == TxnDirection.TRANSFER, categoryId = categoryId, categoryName = categoryName,
        categoryIcon = categoryId?.let { "tabler:receipt" }, merchant = merchant, why = why, note = note, accountName = account,
        transferRole = role, peerAccountName = peer,
    )

    fun seedTxns(): List<RecordTxn> = t1.mapIndexed { i, (offset, key, rupees) ->
        val on = period.startsOn.plusDays(offset.toLong())
        txn(
            "s$i",
            if (key == "salary") TxnDirection.IN else TxnDirection.OUT,
            rupees,
            on,
            "10:%02d:00Z".format(i),
            key,
            names.getValue(key),
        )
    }

    val todayTxns: List<RecordTxn> = listOf(
        txn("t-food", TxnDirection.OUT, 120, today, "12:40:00Z", "food", "Food", merchant = "Chai Point", why = "impulse"),
        txn("t-tr-out", TxnDirection.TRANSFER, 2000, today, "09:00:00Z", null, null, account = "HDFC", role = "from", peer = "Cash"),
        txn("t-tr-in", TxnDirection.TRANSFER, 2000, today, "09:00:00Z", null, null, account = "Cash", role = "to", peer = "HDFC"),
    )

    /** A ₹50 expense yesterday whose category was hard-deleted and that has no merchant, why or note (S-RE-5, "No details"). */
    val orphan = txn("t-orphan", TxnDirection.OUT, 50, today.minusDays(1), "08:00:00Z", "gone", null)

    fun data(txns: List<RecordTxn> = seedTxns() + todayTxns): RecordsData =
        RecordsData(period.id, period, hasPrevious = true, hasNext = false, model = RecordsBuilder.build(period, today, txns))

    fun state(txns: List<RecordTxn> = seedTxns() + todayTxns) = RecordsUiState(data = data(txns), today = today)

    fun emptyState() = state(emptyList())

    private val at = today.atTime(LocalTime.of(18, 10)).atZone(zone).toInstant()

    val expenseDetail = TxnDetail(
        id = "t-food", direction = TxnDirection.OUT, amount = Money.rupees(120), occurredOn = today, occurredAt = at, createdOn = today,
        categoryId = "food", categoryName = "Food", categoryIcon = "tabler:receipt", bucket = Bucket.WANTS, why = "impulse",
        accountId = "hdfc", accountName = "HDFC", peerAccountName = null, merchant = "Chai Point", note = null, source = "manual", version = 2,
    )

    val transferDetail = TxnDetail(
        id = "t-tr-out", direction = TxnDirection.TRANSFER, amount = Money.rupees(2000), occurredOn = today, occurredAt = at, createdOn = today,
        categoryId = null, categoryName = null, categoryIcon = null, bucket = null, why = null,
        accountId = "hdfc", accountName = "HDFC", peerAccountName = "Cash", merchant = null, note = null, source = "manual", version = 1,
    )

    private val choices = EditChoices(
        categories = listOf(EditChoice("food", "Food", "tabler:receipt"), EditChoice("groceries", "Groceries", "tabler:receipt")),
        accounts = listOf(EditChoice("hdfc", "HDFC", "tabler:building-bank"), EditChoice("cash", "Cash", "tabler:cash")),
    )

    fun editForm(amount: String = "120", amountError: Boolean = false) = EditForm(
        amount = amount, categoryId = "food", date = today, note = "", merchant = "Chai Point", accountId = "hdfc", bucket = Bucket.WANTS,
        choices = choices, amountError = amountError,
    )
}
