package app.pennypulse.core.actions.records

import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionKind
import app.pennypulse.core.actions.FeatureKey
import app.pennypulse.core.actions.Sensitivity
import app.pennypulse.domain.budget.RecordTxn
import app.pennypulse.domain.budget.RecordsBoard
import app.pennypulse.domain.budget.RecordsView
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.period.PeriodSpan
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.port.RecordsReader
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** Invented rows (test-only). */
class SearchTransactionsActionTest {
    private val day = LocalDate.parse("2026-07-10")
    private val span = PeriodSpan("cur", LocalDate.parse("2026-07-01"), LocalDate.parse("2026-07-31"))

    private fun txn(
        id: String,
        direction: String,
        category: String?,
        note: String?,
        account: String?,
        role: String? = null,
        peer: String? = null,
    ) = RecordTxn(
        id, direction, role, Money(10_000), day, Instant.EPOCH, day, Instant.EPOCH, "manual", false, null, category, null, null, note, null,
        account, peer, 1,
    )

    private val rows =
        listOf(
            txn("t1", "out", "Food", "Lunch with Ravi", "Wallet"),
            txn("t2", "out", "Travel", null, "Card"),
            txn("t3", "in", "Wages", null, "Card"),
            txn("t4", "transfer", null, null, "Card", role = "from", peer = "Wallet"),
            txn("t4b", "transfer", null, null, "Wallet", role = "to", peer = "Card"),
        )
    private var prepared = 0
    private val periods =
        object : PeriodNavigator {
            override suspend fun prepareCurrent(): String = "cur".also { prepared++ }

            override suspend fun previousPeriodId(fromId: String): String? = null

            override suspend fun nextPeriodId(fromId: String): String? = null
        }
    private val records =
        object : RecordsReader {
            override fun observe(periodId: String): Flow<RecordsView?> =
                flowOf(if (periodId == "cur") RecordsView("cur", span, false, false, RecordsBoard.build(span, day, rows)) else null)
        }
    private val action = SearchTransactionsAction(periods, records)
    private val ctx = ActionContext.MANUAL

    @Test fun notesAreNoteAccountsCoreAndTheRestPublic() {
        val fields = action.spec.outputFields.associate { it.key to it.sensitivity }
        assertEquals(Sensitivity.NOTE, fields["note"])
        assertEquals(Sensitivity.CORE, fields["account"])
        assertEquals(setOf(Sensitivity.PUBLIC), fields.filterKeys { it != "note" && it != "account" }.values.toSet())
        assertEquals(ActionKind.READ, action.spec.kind)
        assertEquals(FeatureKey.READS_BASIC, action.spec.featureKey)
    }

    @Test fun matchesNoteCategoryOrAccountInAnyCase() =
        runTest {
            suspend fun ids(text: String) = (action.run(SearchQuery(text, "cur"), ctx) as PennyResult.Ok).value.map { it.id }.toSet()
            assertEquals(setOf("t1"), ids("ravi"))
            assertEquals(setOf("t2"), ids("TRAVEL"))
            // A transfer shows once (its outgoing leg), found by either account.
            assertEquals(setOf("t1", "t4"), ids("wallet"))
            assertEquals(0, prepared, "a given period is used as is")
        }

    @Test fun noPeriodMeansTheCurrentOne() =
        runTest {
            assertEquals(listOf("t3"), (action.run(SearchQuery("wages"), ctx) as PennyResult.Ok).value.map { it.id })
            assertEquals(1, prepared)
        }

    @Test fun blankTextIsRefusedAndAnUnknownPeriodIsNotFound() =
        runTest {
            assertIs<PennyError.Validation>((action.run(SearchQuery("  ", "cur"), ctx) as PennyResult.Err).error)
            assertEquals(PennyResult.Err(PennyError.NotFound), action.run(SearchQuery("x", "old"), ctx))
        }
}
