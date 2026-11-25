package app.pennypulse.feature.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.pennypulse.core.ai.context.TurnAction
import app.pennypulse.core.ai.context.TurnAskOption
import app.pennypulse.core.ai.harness.Chip
import app.pennypulse.core.ai.harness.ChipAction
import app.pennypulse.core.config.AllowanceInfo
import app.pennypulse.core.ui.preview.PhoneFrame
import app.pennypulse.core.ui.preview.PreviewTheme
import app.pennypulse.domain.chat.AnswerSection
import app.pennypulse.domain.chat.ChatBackground
import app.pennypulse.domain.chat.CloudDetail
import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.StepStatus
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import app.pennypulse.domain.theme.ThemeId
import app.pennypulse.formats.Point
import app.pennypulse.formats.Series
import app.pennypulse.formats.VisualCodec
import app.pennypulse.formats.VisualKind
import app.pennypulse.formats.VisualSpec
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.Instant
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * P13 part H5: the live trace (`design/ai-trace`, S7-C11) in all five themes. Running, a phone step open, a cloud step open, done, a
 * failed call and its retry, and the allowance used up. Invented test values only; the comp's sample figures never appear.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ChatTraceScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val question = ChatItem.User("u1", "Is Alpha going up?", Instant.EPOCH)
    private val results = """[{"key":"s1.this_so_far","value":"₹1,230"},{"key":"s1.saved","value":"{RESULT_1}"}]"""
    private val sent = """{"body":{"question":"is Alpha going up","results":$results}}"""
    private val cloud = CloudDetail(
        sent = sent,
        kept = listOf("YOUR_NAME", "SALARY_AND_INCOME", "BALANCES", "ACCOUNT_NAMES", "OTHER_TRANSACTIONS"),
        reply = "Alpha is ₹1,230 so far, and you have RESULT_1 set aside.",
        swaps = listOf(DataRow("RESULT_1", "₹4,560")),
        checked = 1,
    )
    private val prepare = TraceStep("prepare", StepPlace.PHONE, "Preparer.prepare", "5 words · 0 amounts · 0 dates", ms = 9)
    private val privacy = TraceStep("privacy", StepPlace.PHONE, "PrivacyFloor.shapeOutbound", "5 kinds kept on this phone", ms = 3)
    private val understand = TraceStep(
        "understand",
        StepPlace.CLOUD,
        "ai-converse route",
        "question",
        ms = 1_400,
        cloud = cloud.copy(reply = """{"calls":[{"name":"question","arguments":{"workflow":"category_trend"}}]}""", swaps = emptyList(), checked = null),
        reasoning = listOf("The person names one category, so the trend workflow fits."),
    )
    private val run = TraceStep(
        "run",
        StepPlace.PHONE,
        "category_trend(category=c1, periods=3)",
        "Alpha · up",
        ms = 21,
        data = listOf(DataRow("category", "Alpha"), DataRow("last_month", "₹980"), DataRow("this_so_far", "₹1,230"), DataRow("trend", "up")),
    )
    private val answer = TraceStep("answer", StepPlace.CLOUD, "ai-converse workflow_explain", "1 sentences", ms = 1_900, cloud = cloud)
    private val guard = TraceStep("guard", StepPlace.PHONE, "NumberGuard.check", "1 numbers checked, 0 invented", ms = 2)
    private val done = Trace(listOf(prepare, privacy, understand, run, answer, guard), 3_400, sent, cloud.kept)
    private val chart = VisualSpec(
        kind = VisualKind.VBAR,
        title = "Alpha by month",
        unit = "INR",
        series = listOf(Series("Spent", points = listOf(Point("Sep", 76_000), Point("Oct", 98_000), Point("Nov", 123_000)))),
        alt = "a",
    )
    private val reply = "Alpha is ₹1,230 so far this month, more than last month's ₹980, and the month isn't over yet."
    private val chips = listOf("Show Alpha entries", "Compare with Bravo").map { Chip(it, ChipAction.Say(it)) }

    private fun answered(
        open: Boolean,
        steps: Set<String> = emptySet(),
    ) = ChatUiState(
        items = listOf(question, ChatItem.Answer("a1", reply, done, listOf(chart), chips, askFeedback = true)),
        openTraces = if (open) setOf("a1") else emptySet(),
        openSteps = steps,
    )

    private val running = ChatUiState(
        items = listOf(
            question,
            ChatItem.Live(Trace(listOf(prepare, privacy, understand, run.copy(status = StepStatus.RUNNING, ms = null, result = null, data = emptyList())), 0)),
            ChatItem.Thinking(listOf("“Small steps, every day.”")),
        ),
        working = true,
    )

    private val retried = ChatUiState(
        items = listOf(
            question,
            ChatItem.Live(
                Trace(
                    listOf(
                        prepare,
                        privacy,
                        understand.copy(status = StepStatus.FAILED, result = "no_answer", ms = 20_000, reasoning = emptyList()),
                        understand.copy(retry = true, ms = 1_200, reasoning = emptyList()),
                        TraceStep("check", StepPlace.PHONE, "UnderstandingValidator.check", status = StepStatus.RUNNING),
                    ),
                    0,
                ),
            ),
        ),
        working = true,
    )

    private val limit = ChatUiState(
        items = listOf(question, ChatItem.Note("n1", "${ChatViewModel.ALLOWANCE}|10|10|2026-12-01")),
        allowance = AllowanceInfo.Reached(10, 10, LocalDate.of(2026, 12, 1)),
    )

    /** One composition per test (the rule allows one); the theme is a state, so each theme is a recomposition and its own image. */
    private fun all(
        name: String,
        state: ChatUiState,
        themes: List<ThemeId> = ThemeId.entries,
    ) {
        val theme = mutableStateOf(ThemeId.MIDNIGHT)
        rule.setContent {
            val t = theme.value
            PreviewTheme.current = t
            key(t) {
                PhoneFrame { Box(Modifier.fillMaxSize()) { ChatOverlay(state.copy(background = ChatBackground.SOLID), ChatActions()) } }
            }
        }
        try {
            for (t in themes) {
                theme.value = t
                rule.waitForIdle()
                rule.onRoot().captureRoboImage("src/test/screenshots/trace/$name-${t.name.lowercase()}.png")
            }
        } finally {
            PreviewTheme.current = ThemeId.MIDNIGHT
        }
    }

    private val lilac = listOf(ThemeId.LILAC)

    @Test fun agentAskOpen() = all(
        "agent-ask-open",
        ChatUiState(
            items = listOf(question),
            agentAsk =
            TurnAction.Ask(
                "preference",
                "Which period should we use?",
                listOf(
                    TurnAskOption("This month", "this", null),
                    TurnAskOption("Last month", "last", "The last complete budget period"),
                ),
                "",
                emptyList(),
            ),
        ),
        lilac,
    )

    @Test fun agentAskParked() = all(
        "agent-ask-parked",
        ChatUiState(
            items = listOf(
                question,
                ChatItem.Answer("a", "Your earlier question is paused.", null, emptyList(), listOf(Chip("Resume", ChipAction.Resume("previous")))),
            ),
        ),
        lilac,
    )

    @Test fun agentSections() = all(
        "agent-sections",
        ChatUiState(
            items = listOf(
                question,
                ChatItem.Answer(
                    "a",
                    "",
                    done.copy(
                        sections = listOf(
                            AnswerSection("How did Alpha change?", reply, VisualCodec.encode(chart), listOf("Show entries")),
                            AnswerSection("What about Bravo?", "Bravo stayed steady."),
                        ),
                    ),
                    emptyList(),
                ),
            ),
        ),
        lilac,
    )

    @Test fun agentPlanChange() = all(
        "agent-plan-change",
        ChatUiState(
            items = listOf(
                question,
                ChatItem.Live(
                    Trace(
                        listOf(
                            understand.copy(reasoning = emptyList(), notes = listOf("Changed plan: checking the earlier period.")),
                            run.copy(goal = "How did Alpha change?"),
                        ),
                        100,
                    ),
                ),
            ),
        ),
        lilac,
    )

    @Test fun agentPartial() = all(
        "agent-partial",
        ChatUiState(
            items = listOf(
                question,
                ChatItem.Answer(
                    "a",
                    "",
                    done.copy(
                        sections = listOf(
                            AnswerSection("How did Alpha change?", reply),
                            AnswerSection("What about Bravo?", "I couldn’t finish checking this.", followups = listOf("Check Bravo again")),
                        ),
                    ),
                    emptyList(),
                ),
            ),
        ),
        lilac,
    )

    @Test fun running() = all("running", running)

    @Test fun phoneStepOpen() = all("step-open", answered(open = true, steps = setOf("a1#3")))

    @Test fun cloudStepOpen() = all("cloud-open", answered(open = true, steps = setOf("a1#4")))

    @Test fun done() = all("done", answered(open = false))

    @Test fun failedAndRetried() = all("retried", retried)

    @Test fun limitReached() = all("limit", limit)
}
