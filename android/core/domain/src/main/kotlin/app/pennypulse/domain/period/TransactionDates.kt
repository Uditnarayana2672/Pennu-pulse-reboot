package app.pennypulse.domain.period

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The two local dates a new transaction carries. They can legitimately differ by a day (C-11). */
data class TransactionDates(val occurredOnLocal: LocalDate, val createdOnLocal: LocalDate) {
    companion object {
        /**
         * [chosenOccurredOn] is what the user picked; [createdAt] is the injected clock's instant.
         * `created_on_local` drives the streak (S-G-7); both are frozen at write time and never recomputed
         * when the time zone changes later (C-12).
         */
        fun forNewTransaction(
            chosenOccurredOn: LocalDate?,
            createdAt: Instant,
            zone: ZoneId,
        ): TransactionDates {
            val created = createdAt.atZone(zone).toLocalDate()
            return TransactionDates(chosenOccurredOn ?: created, created)
        }
    }
}
