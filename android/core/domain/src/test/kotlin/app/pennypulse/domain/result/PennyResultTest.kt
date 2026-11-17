package app.pennypulse.domain.result

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PennyResultTest {
    private val notFound: PennyResult<Int> = PennyResult.Err(PennyError.NotFound)

    @Test fun mapTransformsOkAndPassesErrThrough() {
        assertEquals(PennyResult.Ok(4), PennyResult.Ok(2).map { it * 2 })
        assertSame(notFound, notFound.map { it * 2 })
    }

    @Test fun flatMapChainsOkAndShortCircuitsOnErr() {
        assertEquals(PennyResult.Ok("2"), PennyResult.Ok(2).flatMap { PennyResult.Ok(it.toString()) })
        val conflict = PennyResult.Err(PennyError.Conflict("dup"))
        assertEquals(conflict, PennyResult.Ok(2).flatMap { conflict })
        var called = false
        notFound.flatMap {
            called = true
            PennyResult.Ok(it)
        }
        assertTrue(!called, "flatMap must not run the transform on Err")
    }

    @Test fun getOrNullReturnsValueOnlyForOk() {
        assertEquals(7, PennyResult.Ok(7).getOrNull())
        assertNull(notFound.getOrNull())
    }

    @Test fun everyErrorCarriesANonBlankMessageKey() {
        val all: List<PennyError> =
            listOf(
                PennyError.Validation(mapOf("amount" to "required", "category" to "required")),
                PennyError.NotFound,
                PennyError.Conflict("dup"),
                PennyError.NotAllowed("gate_closed"),
                PennyError.Locked,
                PennyError.NeedsConfirmation("confirm_delete_transaction"),
                PennyError.Unavailable(retryable = true),
                PennyError.QuotaExhausted(LocalDate.of(2026, 12, 1)),
                PennyError.Unexpected("E_DB"),
            )
        all.forEach { assertTrue(it.messageKey.isNotBlank(), "$it has no message key") }
        assertEquals("confirm_delete_transaction", PennyError.NeedsConfirmation("confirm_delete_transaction").messageKey)
    }

    @Test fun validationListsEveryBadFieldAtOnce() {
        val error = PennyError.Validation(mapOf("amount" to "required", "category" to "required"))
        assertEquals(setOf("amount", "category"), error.fields.keys)
    }
}
