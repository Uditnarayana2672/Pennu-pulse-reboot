package app.pennypulse.core.data.sms

import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.sms.PayeeMemory
import app.pennypulse.domain.sms.SmsLedger
import java.time.LocalDate
import javax.inject.Inject

class RoomSmsLedger @Inject constructor(private val db: PennyDatabase) : SmsLedger {
    override suspend fun logged(reference: String): Boolean = db.reviewDao().hasReference(reference)

    override suspend fun payee(
        counterparty: String,
        credit: Boolean,
    ): PayeeMemory? {
        val rows = db.reviewDao().acceptedFor(counterparty.lowercase().trim(), if (credit) "in" else "out", RECENT)
        val latest = rows.firstOrNull() ?: return null
        return PayeeMemory(latest.categoryId, latest.note, rows.takeWhile { it.categoryId == latest.categoryId }.size)
    }

    override suspend fun writtenDown(
        amount: Money,
        day: LocalDate,
    ): Boolean = db.reviewDao().sameDay(amount.minor, day.toString(), fromMessage = false)

    override suspend fun fromMessage(
        amount: Money,
        day: LocalDate,
    ): Boolean = db.reviewDao().sameDay(amount.minor, day.toString(), fromMessage = true)

    private companion object {
        const val RECENT = 5
    }
}
