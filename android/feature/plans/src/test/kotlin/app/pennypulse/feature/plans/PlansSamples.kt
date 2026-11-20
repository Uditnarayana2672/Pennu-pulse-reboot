package app.pennypulse.feature.plans

import app.pennypulse.core.billing.PlayPrice
import app.pennypulse.core.billing.Prices
import app.pennypulse.core.billing.Product
import app.pennypulse.core.config.PackStatus
import app.pennypulse.core.config.PlanCell
import app.pennypulse.core.config.PlanRow
import app.pennypulse.core.config.PlansModel
import java.time.LocalDate

/** Invented values for tests and screenshots only: the real table comes from the signed config and Play. */
object PlansSamples {
    private fun row(key: String, free: PlanCell, pro: PlanCell, max: PlanCell) = PlanRow(key, mapOf("free" to free, "pro" to pro, "max" to max))

    private val on = PlanCell(true, null)
    private val off = PlanCell(false, null)

    val rows = listOf(
        row("screens_all", on, on, on),
        row("mistake_check", on, on, on),
        row("cloud_allowance", PlanCell(true, 10), PlanCell(true, 250), PlanCell(true, 300)),
        row("voice_cloud", off, on, on),
        row("sms_reader", off, off, on),
        row("ads", on, off, off),
        row("hologram", on, on, on), // a key the app has no label for: no row
    )

    val free = PlansModel(
        available = true,
        columns = listOf("free", "pro", "max"),
        paidColumns = listOf("pro", "max"),
        rows = rows,
        yourPlan = "free",
        hasPaidPlan = false,
        renewsOn = null,
        keepsEarlierFeatures = false,
        changeAnnouncedFor = null,
        pack = PackStatus.FOR_SALE,
        packFeatures = listOf("slm_logging"),
    )

    val pro = free.copy(
        yourPlan = "pro",
        hasPaidPlan = true,
        renewsOn = LocalDate.of(2026, 12, 20),
        keepsEarlierFeatures = true,
        changeAnnouncedFor = LocalDate.of(2027, 1, 1),
        pack = PackStatus.OWNED,
    )

    val prices = Prices(
        mapOf(
            Product.PRO_MONTHLY to PlayPrice("₹149.00", 149_000_000, "INR"),
            Product.PRO_YEARLY to PlayPrice("₹1,499.00", 1_499_000_000, "INR"),
            Product.MAX_MONTHLY to PlayPrice("₹299.00", 299_000_000, "INR"),
            Product.MAX_YEARLY to PlayPrice("₹2,999.00", 2_999_000_000, "INR"),
            Product.SLM_PACK to PlayPrice("₹109.00", 109_000_000, "INR"),
        ),
    )
}
