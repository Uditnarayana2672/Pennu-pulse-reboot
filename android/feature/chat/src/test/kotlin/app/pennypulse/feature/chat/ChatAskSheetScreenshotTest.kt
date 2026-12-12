package app.pennypulse.feature.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ai.afford.AskSheet
import app.pennypulse.core.ai.afford.CutRow
import app.pennypulse.core.ai.afford.CutSheet
import app.pennypulse.core.ai.afford.SheetField
import app.pennypulse.core.ai.afford.SheetOption
import app.pennypulse.core.ai.afford.SheetRow
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.affordability.AskId
import app.pennypulse.domain.affordability.AskKind
import app.pennypulse.domain.affordability.InputKind
import app.pennypulse.domain.theme.ThemeId
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The asks of LLD 24 N13, N23, N25 and N27 in all five themes: the facts card, the EMI offer form, the cut picker and a multi-select. Invented values. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatAskSheetScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun ask(text: String, sheet: AskSheet) = TurnAction.Ask("afford_card", text, emptyList(), "", emptyList(), sheet)

    private val factsAsk = ask(
        "Before I check, are these right?",
        AskSheet(
            AskId.A2, AskKind.CONFIRM_FACTS, "So I use your real numbers.", emptyList(), false, null, true,
            rows = listOf(
                SheetRow("balance", "Balance across accounts", InputKind.AMOUNT, "₹82,400"),
                SheetRow("income", "Monthly salary", InputKind.AMOUNT, "₹60,000"),
                SheetRow("salary_day", "Salary day", InputKind.DAY, "1"),
                SheetRow("fixed_costs", "Fixed monthly costs", InputKind.AMOUNT, "₹22,000"),
            ),
            confirm = "All correct", skip = "Skip",
        ),
    )

    private val offerAsk = ask(
        "Your EMI offer",
        AskSheet(
            AskId.A11, AskKind.FORM, "So I can check it against your salary dates.", emptyList(), false, null, true,
            fields = listOf(
                SheetField("months", "Months", InputKind.NUMBER, false, listOf(3, 6, 9, 12, 18, 24).map { SheetOption("m$it", "$it months") }, null),
                SheetField("monthly", "Monthly amount", InputKind.AMOUNT, false, emptyList(), "7825"),
                SheetField(
                    "type",
                    "Type",
                    InputKind.TEXT,
                    false,
                    listOf(SheetOption("no_cost", "No-cost"), SheetOption("with_interest", "With interest")),
                    null,
                ),
                SheetField("fee", "Processing fee", InputKind.AMOUNT, true, emptyList(), null),
            ),
            confirm = "Check this offer", skip = "Skip",
        ),
    )

    private val cutsAsk = ask(
        "Which spending can you cut?",
        AskSheet(
            AskId.A14, AskKind.FORM, null, emptyList(), false, null, true,
            cut = CutSheet(
                listOf(CutRow("eating", "Eating out", "2300", ""), CutRow("shop", "Shopping", "1000", ""), CutRow("fun", "Entertainment", "0", "")),
                "Still ₹2,300 short",
            ) { edited -> if ((edited["eating"]?.toIntOrNull() ?: 0) >= 3300) "✓ Safe by 12 Jan" else "Still ₹2,300 short" },
            confirm = "Use these cuts", skip = "Skip",
        ),
    )

    private val methodAsk = ask(
        "Paying in full today isn't safe. Which can you consider?",
        AskSheet(
            AskId.A8,
            AskKind.MULTI,
            "So I only suggest ways you'd use.",
            listOf(SheetOption("wait", "Wait, then pay in full"), SheetOption("emi", "EMI"), SheetOption("partial", "Part now, rest later")),
            true,
            null,
            true,
            confirm = "Done",
        ),
    )

    private fun shoot(ask: TurnAction.Ask, name: String) {
        val state = ChatUiState(
            items = listOf(ChatItem.User("u1", "Can I buy a laptop for 45000?", Instant.EPOCH)),
            agentAsk = ask,
            agentId = "q1",
        )
        rule.setContent { PhoneFrame { Box(Modifier.fillMaxSize()) { ChatOverlay(state, ChatActions()) } } }
        rule.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    }

    @Test fun factsMidnight() = shoot(factsAsk, "chat-ask-facts")

    @Test fun factsDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot(factsAsk, "chat-ask-facts-daylight") }

    @Test fun factsParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot(factsAsk, "chat-ask-facts-parchment") }

    @Test fun factsRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot(factsAsk, "chat-ask-facts-royal") }

    @Test fun factsLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot(factsAsk, "chat-ask-facts-lilac") }

    @Test fun offerMidnight() = shoot(offerAsk, "chat-ask-offer")

    @Test fun offerDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot(offerAsk, "chat-ask-offer-daylight") }

    @Test fun offerParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot(offerAsk, "chat-ask-offer-parchment") }

    @Test fun offerRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot(offerAsk, "chat-ask-offer-royal") }

    @Test fun offerLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot(offerAsk, "chat-ask-offer-lilac") }

    @Test fun cutsMidnight() = shoot(cutsAsk, "chat-ask-cuts")

    @Test fun cutsDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot(cutsAsk, "chat-ask-cuts-daylight") }

    @Test fun cutsParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot(cutsAsk, "chat-ask-cuts-parchment") }

    @Test fun cutsRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot(cutsAsk, "chat-ask-cuts-royal") }

    @Test fun cutsLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot(cutsAsk, "chat-ask-cuts-lilac") }

    @Test fun methodMidnight() = shoot(methodAsk, "chat-ask-method")

    @Test fun methodDaylight() = PreviewTheme.with(ThemeId.DAYLIGHT) { shoot(methodAsk, "chat-ask-method-daylight") }

    @Test fun methodParchment() = PreviewTheme.with(ThemeId.PARCHMENT) { shoot(methodAsk, "chat-ask-method-parchment") }

    @Test fun methodRoyal() = PreviewTheme.with(ThemeId.ROYAL) { shoot(methodAsk, "chat-ask-method-royal") }

    @Test fun methodLilac() = PreviewTheme.with(ThemeId.LILAC) { shoot(methodAsk, "chat-ask-method-lilac") }
}
