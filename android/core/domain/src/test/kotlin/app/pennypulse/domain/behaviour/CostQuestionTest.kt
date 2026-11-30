package app.pennypulse.domain.behaviour

import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.money.Money
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Found on a phone on 29 Nov 2026: "what did that dinner cost me?" also told of a bracelet, a lunch and a two-category cluster. */
class CostQuestionTest {
    private val dinner = e("2026-11-17", 4_000, "food", "team dinner", id = "dinner")
    private val bracelet = e("2026-11-12", 3_500, "shopping", "bracelet", id = "bracelet")
    private val back = e("2026-11-19", 2_500, null, "dinner share", id = "back")

    private val everyday: List<SpendEntry> = Coverage.days(d("2026-11-01"), d("2026-11-23")).flatMap {
        listOf(e(it.toString(), 200, "food"), e(it.toString(), 100, "shopping"))
    }

    private fun slice(entries: List<SpendEntry>) = BehaviourFixtures.slice(entries, cat("food", 8_000), cat("shopping", 6_000))
        .copy(incoming = listOf(back))

    private fun linked(slice: LedgerSlice): LedgerSlice {
        fun side(entry: SpendEntry) = LinkSide(entry.id, entry.amount, entry.date, entry.categoryId, entry.categoryName, null, entry.note)
        val link = LinkedMoney(LinkKind.REPAYMENT, Money.rupees(2_500), side(back), side(dinner))
        return Recoveries.of(listOf(link)).net(slice)
    }

    private fun cost(slice: LedgerSlice, about: String?) =
        BehaviourFixtures.analyse(slice, QuestionFrame(asks = setOf(SpendAsk.OCCASION_COST), about = about), "2026-11-24")

    private val oneOffs = setOf(FindingType.OCCASION, FindingType.CLUSTER)

    private fun Analysis.toldOf() = findings.filter { it.type in oneOffs }.flatMap { it.evidence }.toSet()

    @Test fun aCostQuestionTellsOnlyOfThePaymentItNames() {
        val a = cost(slice(everyday + dinner + bracelet), "dinner")
        assertEquals(setOf("dinner"), a.toldOf(), a.en().toString())
        assertTrue(a.findings.none { it.type == FindingType.CLUSTER }, a.en().toString())
        assertTrue(a.findings.any { it.type == FindingType.REPAYMENT_CANDIDATE }, a.en().toString())
    }

    @Test fun onceTheMoneyIsBackNothingElseIsToldInItsPlace() {
        // At ₹1,500 the dinner may no longer stand out, so the bracelet must not take its place.
        val a = cost(linked(slice(everyday + dinner + bracelet)), "dinner")
        assertTrue("bracelet" !in a.toldOf(), a.en().toString())
        assertTrue(a.en().any { "it cost you ₹1,500" in it }, a.en().toString())
    }

    @Test fun anotherPaymentsMoneyBackIsNotToldForTheNamedOne() {
        val ride = e("2026-11-10", 900, "shopping", "cab home", id = "cab")
        val rideBack = e("2026-11-11", 300, null, "cab split", id = "cabback")
        val base = linked(slice(everyday + dinner + ride))
        fun side(entry: SpendEntry) = LinkSide(entry.id, entry.amount, entry.date, entry.categoryId, entry.categoryName, null, entry.note)
        val both = Recoveries.of(listOf(LinkedMoney(LinkKind.REPAYMENT, Money.rupees(300), side(rideBack), side(ride)))).net(base)
        val a = cost(both, "dinner")
        assertEquals(listOf("dinner"), a.findings.single { it.type == FindingType.PERSONAL_COST }.evidence, a.en().toString())
        assertTrue(a.findings.none { it.type == FindingType.COST_TOTAL }, a.en().toString())
    }

    /** Asked as a follow-up, the question also carries a total, of whatever the earlier question was about. */
    @Test fun aFollowUpAboutANamedPaymentDoesNotOpenWithAnUnrelatedTotal() {
        val frame = QuestionFrame(asks = setOf(SpendAsk.TOTAL, SpendAsk.OCCASION_COST), about = "dinner")
        listOf(slice(everyday + dinner + bracelet), linked(slice(everyday + dinner + bracelet))).forEach { s ->
            val a = BehaviourFixtures.analyse(s, frame, "2026-11-24")
            assertTrue(a.findings.none { it.type == FindingType.TOTAL }, a.en().toString())
            assertTrue("bracelet" !in a.toldOf(), a.en().toString())
        }
    }

    @Test fun theTotalStaysWhenNothingCanBeSaidAboutTheNamedPayment() {
        val frame = QuestionFrame(asks = setOf(SpendAsk.TOTAL, SpendAsk.OCCASION_COST), about = "picnic")
        val a = BehaviourFixtures.analyse(slice(everyday), frame, "2026-11-24")
        assertTrue(a.findings.any { it.type == FindingType.TOTAL }, a.en().toString())
    }

    @Test fun aQuestionThatNamesNothingStillTellsOfTheBiggestOneOffs() {
        val a = cost(slice(everyday + dinner + bracelet), null)
        assertTrue(setOf("dinner", "bracelet").all { it in a.toldOf() }, a.en().toString())
    }
}
