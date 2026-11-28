package app.pennypulse.domain.behaviour

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.behaviour.BehaviourFixtures.cat
import app.pennypulse.domain.behaviour.BehaviourFixtures.d
import app.pennypulse.domain.behaviour.BehaviourFixtures.e
import app.pennypulse.domain.behaviour.BehaviourFixtures.en
import app.pennypulse.domain.money.Money
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** P17 part H (LLD 23 §4.4, §5.8, DS-11, DS-12): personal cost through confirmed links only. */
class LinksTest {
    private fun rupees(n: Long) = Money.rupees(n)

    private val dinner = e("2026-11-21", 4_000, "food", "team dinner", id = "dinner")
    private val first = e("2026-11-23", 2_500, null, "dinner share", id = "first")

    private fun side(entry: SpendEntry) = LinkSide(entry.id, entry.amount, entry.date, entry.categoryId, entry.categoryName, null, entry.note)

    private fun link(back: SpendEntry, amount: Long, payment: SpendEntry = dinner) =
        LinkedMoney(LinkKind.REPAYMENT, rupees(amount), side(back), side(payment))

    private fun slice(entries: List<SpendEntry> = listOf(dinner), incoming: List<SpendEntry> = listOf(first), choices: SpendChoiceData = SpendChoiceData()) =
        BehaviourFixtures.slice(entries, cat("food", 3_000)).copy(incoming = incoming, choices = choices)

    private fun net(slice: LedgerSlice, vararg links: LinkedMoney) = Recoveries.of(links.toList()).net(slice)

    private fun analyse(slice: LedgerSlice, vararg asks: SpendAsk, period: FramePeriod = FramePeriod.ThisPeriod, today: String = "2026-11-24") =
        BehaviourFixtures.analyse(slice, QuestionFrame(asks = asks.toSet(), period = period, about = "dinner"), today)

    @Test fun fourThousandLessAConfirmedTwoThousandFiveHundredCostsFifteenHundred() {
        val netted = net(slice(), link(first, 2_500))
        val entry = netted.entries.single()
        assertEquals(rupees(1_500), entry.amount)
        assertEquals(rupees(4_000), entry.paid)
        assertEquals(rupees(2_500), entry.recovered)
        assertTrue(netted.incoming.isEmpty(), "money that settled a payment is not income")
        val a = analyse(netted, SpendAsk.TOTAL, SpendAsk.OVERRUN)
        assertEquals(rupees(1_500), a.total)
        assertTrue("You paid ₹4,000 in Food on 21 Nov and ₹2,500 came back, so it cost you ₹1,500." in a.en(), a.en().toString())
        assertTrue(a.findings.none { it.type == FindingType.OVER_LIMIT }, "within the ₹3,000 budget once counted")
    }

    @Test fun anUnconfirmedCreditChangesNoNumberAndIsOnlyAskedAboutForACostQuestion() {
        val plain = analyse(slice(), SpendAsk.TOTAL, SpendAsk.OVERRUN)
        assertEquals(rupees(4_000), plain.total)
        assertTrue(plain.findings.none { it.type == FindingType.REPAYMENT_CANDIDATE || it.type == FindingType.PERSONAL_COST })
        val asked = analyse(slice(), SpendAsk.TOTAL, SpendAsk.OCCASION_COST)
        assertEquals(rupees(4_000), asked.total)
        assertTrue("₹2,500 came in on 23 Nov. Was it for the ₹4,000 payment on 21 Nov?" in asked.en(), asked.en().toString())
    }

    @Test fun aRefusedPairIsNeverOfferedAgain() {
        val refused = SpendChoiceData(dismissals = listOf(Dismissal(LinkRejection.signature("first", "dinner"))))
        val a = analyse(slice(choices = refused), SpendAsk.OCCASION_COST)
        assertTrue(a.findings.none { it.type == FindingType.REPAYMENT_CANDIDATE })
    }

    @Test fun severalPeoplePayBackPartsAndTheNextShareIsStillFound() {
        val one = e("2026-11-22", 1_000, null, id = "one")
        val two = e("2026-11-23", 1_000, null, id = "two")
        val netted = net(slice(incoming = listOf(one, two)), link(one, 1_000))
        val a = analyse(netted, SpendAsk.OCCASION_COST)
        // A quarter of what was paid, although only ₹3,000 of the cost is left.
        val candidate = a.findings.single { it.type == FindingType.REPAYMENT_CANDIDATE }
        assertEquals(listOf("dinner", "two"), candidate.evidence)
        val both = net(slice(incoming = listOf(one, two)), link(one, 1_000), link(two, 1_000))
        assertEquals(rupees(2_000), both.entries.single().amount)
    }

    @Test fun oneRepaymentCanSettleTwoPaymentsAndNeverMoreThanEitherSideHolds() {
        val lunch = e("2026-11-20", 600, "food", "lunch", id = "lunch")
        val recoveries = Recoveries.of(listOf(link(first, 2_000), link(first, 600, lunch), link(first, 600, lunch)))
        assertEquals(rupees(2_000), recoveries.recovered("dinner"))
        assertEquals(rupees(500), recoveries.recovered("lunch"))
        assertEquals(rupees(2_500), recoveries.used("first"))
    }

    @Test fun aDecemberSettlementLeavesNovembersDinnerInNovemberAndIsNotDecemberIncome() {
        val periods = BehaviourFixtures.periods + app.pennypulse.domain.period.PeriodSpan("dec", d("2026-12-01"), d("2026-12-31"))
        val late = e("2026-12-05", 2_500, null, "dinner share", id = "late")
        val salary = e("2026-12-01", 50_000, null, id = "pay")
        val netted = net(slice(incoming = listOf(salary, late)).copy(periods = periods), link(late, 2_500))
        assertEquals(listOf("pay"), netted.incoming.map { it.id })
        val november = analyse(netted, SpendAsk.TOTAL, period = FramePeriod.LastPeriod, today = "2026-12-06")
        assertEquals(rupees(1_500), november.total)
        val december = analyse(netted, SpendAsk.TOTAL, today = "2026-12-06")
        assertEquals(Money.ZERO, december.total)
    }

    @Test fun theCostSentencesRenderInThreeLanguages() {
        val lunch = e("2026-11-20", 600, "food", "lunch", id = "lunch")
        val one = analyse(net(slice(), link(first, 2_500)), SpendAsk.TOTAL)
        val two = analyse(net(slice(listOf(dinner, lunch)), link(first, 2_000), link(first, 500, lunch)), SpendAsk.TOTAL)
        assertTrue(two.findings.any { it.type == FindingType.COST_TOTAL })
        Language.entries.forEach { language ->
            (one.facts(language, FindingSlots.Plain, 2026) + two.facts(language, FindingSlots.Plain, 2026)).forEach { assertFalse("{" in it, it) }
        }
    }
}
