package app.pennypulse.domain.sms

import app.pennypulse.domain.money.Money
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/**
 * What the entries already accepted for this payee say: the category and words of the latest one, and how many in a row agreed on
 * that category.
 */
data class PayeeMemory(val categoryId: String, val note: String?, val agreed: Int)

/** Port: what Records already holds, for bank messages. */
interface SmsLedger {
    /** Whether this message was logged before, an entry since deleted included. */
    suspend fun logged(reference: String): Boolean

    /** Only entries the person accepted count: one still under To review teaches nothing. Null for a payee never accepted. */
    suspend fun payee(
        counterparty: String,
        credit: Boolean,
    ): PayeeMemory?

    /** An entry of this amount and day that did not come from a message: perhaps this payment, already written down. */
    suspend fun writtenDown(
        amount: Money,
        day: LocalDate,
    ): Boolean

    /** An entry of this amount and day that a message made. */
    suspend fun fromMessage(
        amount: Money,
        day: LocalDate,
    ): Boolean
}

/**
 * The "log from bank messages" setting. [offered] is false where the app was built without the permission (the store build) or the
 * plan hides the feature; [canRead] is false until there is a phone model or a cloud plan (Udit, 25 Dec 2026).
 */
data class SmsLoggingState(val offered: Boolean = false, val canRead: Boolean = false, val enabled: Boolean = false)

interface SmsLogging {
    fun observe(): Flow<SmsLoggingState>

    /** Turning it on starts from now: messages already in the inbox are never read. */
    suspend fun setEnabled(on: Boolean)
}
