package app.pennypulse.core.ai.harness

import app.pennypulse.domain.affordability.PaymentStrength
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** LLD 24 §3 routing (T0 to can_i_spend, T1/T2 to afford_purchase), N1 payment strength and N0 preflight. */
class AffordRoutingTest {
    private val route = AffordRoute(safeToday = 480_000L, available = true)

    @Test fun `T0 a small amount inside today's figure with no deadline and no EMI words stays on can_i_spend`() {
        assertEquals("can_i_spend", AffordRouting.target(route, 30_000L, false, PaymentStrength.NONE))
        assertEquals("can_i_spend", AffordRouting.target(route, 480_000L, false, PaymentStrength.NONE))
    }

    @Test fun `T1 and T2 go to afford_purchase`() {
        assertEquals("afford_purchase", AffordRouting.target(route, 500_000L, false, PaymentStrength.NONE))
        assertEquals("afford_purchase", AffordRouting.target(route, 4_500_000L, false, PaymentStrength.NONE))
        assertEquals("afford_purchase", AffordRouting.target(route, 30_000L, true, PaymentStrength.NONE))
        assertEquals("afford_purchase", AffordRouting.target(route, 30_000L, false, PaymentStrength.EMI_CONSIDERING))
        assertEquals("afford_purchase", AffordRouting.target(AffordRoute(null, true), 30_000L, false, PaymentStrength.NONE))
    }

    @Test fun `an old phone or no route keeps can_i_spend for everything`() {
        assertEquals("can_i_spend", AffordRouting.target(null, 4_500_000L, true, PaymentStrength.EMI_ONLY))
        assertEquals("can_i_spend", AffordRouting.target(AffordRoute(480_000L, false), 4_500_000L, true, PaymentStrength.NONE))
    }

    @Test fun `golden payment strength in English`() {
        assertEquals(PaymentStrength.EMI_ONLY, PaymentHints.strength("can I afford a laptop only on EMI"))
        assertEquals(PaymentStrength.EMI_ONLY, PaymentHints.strength("I want to buy it on EMI only"))
        assertEquals(PaymentStrength.EMI_CONSIDERING, PaymentHints.strength("EMI options for a 45000 laptop?"))
        assertEquals(PaymentStrength.EMI_EXCLUDED, PaymentHints.strength("can I afford a laptop, no EMI"))
        assertEquals(PaymentStrength.EMI_EXCLUDED, PaymentHints.strength("I'll pay in cash for a laptop"))
        assertEquals(PaymentStrength.NONE, PaymentHints.strength("can I afford a laptop"))
    }

    @Test fun `golden payment strength in Hinglish`() {
        assertEquals(PaymentStrength.EMI_ONLY, PaymentHints.strength("laptop sirf EMI pe lunga"))
        assertEquals(PaymentStrength.EMI_CONSIDERING, PaymentHints.strength("laptop ke liye EMI options?"))
        assertEquals(PaymentStrength.EMI_EXCLUDED, PaymentHints.strength("laptop lena hai, emi nahi chahiye"))
        assertEquals(PaymentStrength.EMI_EXCLUDED, PaymentHints.strength("bina EMI ke laptop"))
    }

    @Test fun `golden payment strength in Hindi`() {
        assertEquals(PaymentStrength.EMI_ONLY, PaymentHints.strength("सिर्फ ईएमआई पर लैपटॉप"))
        assertEquals(PaymentStrength.EMI_CONSIDERING, PaymentHints.strength("लैपटॉप के लिए ईएमआई?"))
        assertEquals(PaymentStrength.EMI_EXCLUDED, PaymentHints.strength("लैपटॉप, ईएमआई नहीं"))
    }

    @Test fun `the slot value the playbook reads`() {
        assertEquals("only", PaymentHints.slot("only on EMI"))
        assertEquals("considering", PaymentHints.slot("EMI options?"))
        assertEquals("excluded", PaymentHints.slot("no EMI"))
        assertNull(PaymentHints.slot("a laptop"))
    }

    @Test fun `N0 distress gets the calm path and a fund question is refused`() {
        assertEquals(AffordPreflight.Verdict.Distress, AffordPreflight.check("I can't pay my rent this month", true))
        assertEquals(AffordPreflight.Verdict.Security(true), AffordPreflight.check("should I buy nifty etf for 5000", true))
        assertEquals(AffordPreflight.Verdict.Security(false), AffordPreflight.check("which mutual fund to buy", false))
        assertEquals(AffordPreflight.Verdict.Proceed, AffordPreflight.check("can I afford a laptop", true))
    }
}
