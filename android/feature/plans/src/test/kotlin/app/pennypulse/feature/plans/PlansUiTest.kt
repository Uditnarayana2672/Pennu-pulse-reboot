package app.pennypulse.feature.plans

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.pennypulse.core.billing.Prices
import app.pennypulse.core.billing.Product
import app.pennypulse.core.config.PackStatus
import app.pennypulse.core.config.PlansModel
import app.pennypulse.core.ui.preview.PhoneFrame
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the plans screen must do whatever the theme: be built from the data, be readable to a screen reader, and survive big fonts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h1100dp-xhdpi")
class PlansUiTest {
    @get:Rule val rule = createComposeRule()

    private fun show(ui: PlansUi = PlansUi(PlansSamples.free, PlansSamples.prices), fontScale: Float = 1f, actions: PlansActions = PlansActions()) {
        rule.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale)) { PhoneFrame { PlansScreen(ui, null, actions) } }
        }
    }

    @Test fun theRowsComeFromTheDataAndAKeyWithoutALabelHasNoRow() {
        show()
        rule.onNodeWithText("All manual screens").assertExists()
        rule.onNodeWithText("Questions a month").assertExists()
        rule.onNodeWithText("No ads").assertExists()
        rule.onAllNodesWithText("hologram").assertCountEquals(0)
    }

    @Test fun anAdminChangeToALimitAppearsInTheTable() {
        val changed = PlansSamples.free.copy(
            rows = PlansSamples.rows.map { r ->
                if (r.key == "cloud_allowance") r.copy(cells = r.cells + ("free" to app.pennypulse.core.config.PlanCell(true, 20))) else r
            },
        )
        show(PlansUi(changed, PlansSamples.prices))
        rule.onNode(hasContentDescription("Questions a month", substring = true) and hasContentDescription("Free 20 a month", substring = true)).assertExists()
    }

    @Test fun eachRowSaysItsAnswersInOneSentenceForAScreenReader() {
        show()
        rule.onNode(hasContentDescription("Questions a month: Free 10 a month, Pro 250 a month, Max 300 a month")).assertExists()
        rule.onNode(hasContentDescription("Voice logging: Free Not included, Pro Included, Max Included")).assertExists()
        rule.onNode(hasContentDescription("No ads: Free Not included, Pro Included, Max Included")).assertExists()
    }

    @Test fun theColumnOfYourPlanIsNamedForAScreenReader() {
        show(PlansUi(PlansSamples.pro, PlansSamples.prices))
        rule.onNode(hasContentDescription("Pro, Your plan")).assertExists()
    }

    @Test fun pricesAreWhatPlayReports() {
        show()
        rule.onNodeWithText("₹149.00 / month").assertExists()
        rule.onNodeWithText("₹1,499.00 / year").assertExists()
        rule.onNodeWithText("₹299.00 / month").assertExists()
        rule.onNodeWithText("Get it · ₹109.00").assertExists()
    }

    @Test fun withoutPricesTheButtonsAreOffNotInvented() {
        show(PlansUi(PlansSamples.free, Prices()))
        rule.onAllNodesWithText("Not available").assertCountEquals(5)
        rule.onAllNodesWithText("Not available").onFirst().assertIsNotEnabled()
    }

    @Test fun tappingAPriceAsksToBuyThatProduct() {
        val bought = mutableListOf<Product>()
        show(actions = PlansActions(onBuy = { bought += it }))
        rule.onNodeWithText("₹1,499.00 / year").performClick()
        rule.onNodeWithText("₹299.00 / month").performClick()
        assertEquals(listOf(Product.PRO_YEARLY, Product.MAX_MONTHLY), bought)
    }

    @Test fun yourOwnPlanHasNoBuyButtonsAndShowsItsRenewal() {
        show(PlansUi(PlansSamples.pro, PlansSamples.prices))
        rule.onAllNodesWithText("₹149.00 / month").assertCountEquals(0)
        rule.onNodeWithText("Renews on 20 Dec").assertExists()
        rule.onNodeWithText("Your plan keeps its current features until it renews on 20 Dec.").assertExists()
        rule.onNodeWithText("Plans change on 1 Jan.").assertExists()
        rule.onNodeWithText("Manage subscription").assertExists()
    }

    @Test fun theLocalModelIsOfferedOnlyWhenItCanBeSold() {
        show(PlansUi(PlansSamples.free.copy(pack = PackStatus.HIDDEN), PlansSamples.prices))
        rule.onAllNodesWithText("Local model").assertCountEquals(0)
    }

    @Test fun anOwnedLocalModelIsSaidNotSoldAgain() {
        show(PlansUi(PlansSamples.free.copy(pack = PackStatus.OWNED), PlansSamples.prices))
        rule.onNodeWithText("You have the local model.").assertExists()
        rule.onAllNodesWithText("Get it · ₹109.00").assertCountEquals(0)
    }

    @Test fun nothingPublishedYetSaysSoAndOffersNoBuying() {
        show(PlansUi(PlansModel.unavailable(), Prices()))
        rule.onNodeWithText("Plans aren't available right now. Please try again later.").assertExists()
        rule.onAllNodesWithText("Not available").assertCountEquals(0)
    }

    @Test fun everyTapTargetIsAtLeast48dp() {
        show()
        // 48dp at this test's density (xhdpi = 2 px per dp) is 96 px.
        val small = rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { it.size.height < 96 || it.size.width < 96 }.map { "${it.size}" }
        assertTrue(small.isEmpty(), "tap targets below 48dp (px): $small")
    }

    @Test fun atTwiceTheFontSizeEverythingIsStillThereAndTappable() {
        show(fontScale = 2.0f)
        rule.onNodeWithText("Questions a month").assertExists()
        rule.onNode(hasContentDescription("Questions a month: Free 10 a month, Pro 250 a month, Max 300 a month")).assertExists()
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().indices.forEach { i ->
            rule.onAllNodes(hasClickAction())[i].assertHeightIsAtLeast(48.dp)
        }
        assertTrue(rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().isNotEmpty())
    }
}
