package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.AccountChoice
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.AskBack as AskBackField
import app.pennypulse.domain.ai.AskReply
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.DateChoice
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.OutOfScopeKind
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.SetupKind
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Test

/** P13 part E7: the harness with a fake Understander, for AI-U01, AI-U02, AI-U03 and the LLD 21 §19 rows marked Fixed. */
class HarnessTest {
    private val clock = MutableClock()
    private val desk = FakeDesk()
    private val model = ScriptedModel()
    private val answers = RecordingAnswerer()
    private var gate: FeatureGate = Fixture.allowAll
    private val workflows = WorkflowCatalog { id -> if (id == "budget_status_category") WorkflowInfo(id, FeatureKeys.READS_BASIC, runnable = true) else null }
    private var requestIds = 0
    private var readiness = CloudReadiness.READY
    private var onPhone = false

    private val harness by lazy {
        Harness(
            context = HarnessContext { Fixture.context().snapshot().copy(cloud = readiness) },
            understanders = model,
            validator = UnderstandingValidator(workflows) { gate.canUse(it) },
            router = Router(Fixture.ids()),
            desk = desk,
            gate = FeatureGate { gate.canUse(it) },
            clock = clock,
            newRequestId = { "req-${++requestIds}" },
            questions = answers,
            local = LocalModelReady { onPhone },
        )
    }

    private fun reply(build: (PreparedInput) -> List<Segment>) {
        model.next = { PennyResult.Ok(Understanding(build(it), "fake")) }
    }

    private fun log(
        p: PreparedInput,
        from: String,
        to: String,
        amount: AmountChoice,
        category: CategoryChoice = CategoryChoice.Existing(Fixture.food.id),
        ask: AskBackField? = null,
    ) = Segment(p.at(from)..p.at(to), Intent.LOG, SegmentFields.Log(Direction.EXPENSE, amount, category), ask)

    private suspend fun send(text: String) = harness.handle(UserMessage(text)).toList()

    private fun List<HarnessEvent>.asked() = filterIsInstance<HarnessEvent.Asked>().map { it.card }

    private fun List<HarnessEvent>.replies() = filterIsInstance<HarnessEvent.Replied>().map { it.text }

    // ------------------------------------------------------------------ AI-U01
    @Test fun aiU01_threeEntriesBecomeOneFormWithANewCategoryRowAndNothingIsSaved() = runTest {
        reply { p ->
            listOf(
                log(p, "auto", "250", AmountChoice.Candidate(p.amountAt("250")), CategoryChoice.Existing(Fixture.transport.id)),
                log(p, "khana", "300", AmountChoice.Candidate(p.amountAt("300"))),
                log(p, "kapda", "400", AmountChoice.Candidate(p.amountAt("400")), CategoryChoice.New(p.at("kapda")..p.at("kapda"))),
            )
        }
        val events = send("auto 250, khana 300 aur kapda 400")

        val rows = desk.rows()
        assertEquals(listOf(25_000L, 30_000L, 40_000L), rows.map { it.amount?.minor })
        assertEquals(listOf(Fixture.transport.id, Fixture.food.id, null), rows.map { it.categoryId })
        assertEquals("Kapda", rows[2].newCategoryName)
        assertEquals(1, desk.batches.size, "one form")
        assertEquals(HarnessEvent.Proposed(listOf("b1"), 3, joined = false), events.filterIsInstance<HarnessEvent.Proposed>().single())
        assertTrue(events.asked().isEmpty())
        // R14: no date said = today on the local calendar; no account said = the default, marked as a guess.
        assertTrue(rows.all { it.date == Fixture.today && it.accountId == Fixture.cash.id })
    }

    @Test fun theTraceHasOneFinishedStepPerRealStepAndEndsWithDone() = runTest {
        reply { p -> listOf(log(p, "auto", "250", AmountChoice.Candidate("a1"))) }
        val events = send("auto 250")
        val started = events.filterIsInstance<HarnessEvent.StepStarted>()
        val ended = events.filter { it is HarnessEvent.StepFinished || it is HarnessEvent.StepFailed }
        assertEquals(started.map { it.stepId }, ended.map { (it as? HarnessEvent.StepFinished)?.stepId ?: (it as HarnessEvent.StepFailed).stepId })
        assertEquals(listOf(StepName.PREPARE, StepName.UNDERSTAND, StepName.CHECK, StepName.ROUTE, StepName.PROPOSE), started.map { it.name })
        assertEquals(started.size, assertIs<HarnessEvent.Done>(events.last()).steps)
        val trace = TraceRecorder.fold(events)!!
        assertEquals(listOf("prepare", "understand", "check", "route", "propose"), trace.steps.map { it.name })
    }

    @Test fun theCloudStepsShowWhatWasSentAndWhatWasKept() = runTest {
        model.onCall = { it.sink.shaped("""{"body":"x"}""", "masked", setOf(app.pennypulse.core.ai.privacy.KeptItem.BALANCES), 0, 3) }
        reply { p -> listOf(log(p, "auto", "250", AmountChoice.Candidate("a1"))) }
        val events = send("auto 250")
        val started = events.filterIsInstance<HarnessEvent.StepStarted>()
        assertEquals(Where.CLOUD, started.single { it.name == StepName.UNDERSTAND }.where)
        assertEquals(Where.PHONE, started.single { it.name == StepName.PRIVACY }.where)
        val trace = TraceRecorder.fold(events)!!
        assertEquals("""{"body":"x"}""", trace.sent)
        assertEquals(listOf("BALANCES"), trace.kept)
        assertEquals(listOf("masked"), harness.state.turns)
    }

    /** Review fix: the masked text joined the history before the call, so a failed call that was asked again left the turn twice. */
    @Test fun aFailedCallLeavesNoTurnInTheHistoryAndTheRetryAddsItOnce() = runTest {
        val shaped: suspend (CloudCall) -> Unit = { it.sink.shaped("""{"body":"x"}""", "masked auto 250", emptySet(), 0, 1) }
        model.onCall = {
            shaped(it)
            it.sink.stopped(Stop.Offline)
        }
        model.next = { PennyResult.Err(PennyError.Unavailable(retryable = true)) }
        send("auto 250")
        assertEquals(emptyList(), harness.state.turns, "nothing was answered, so nothing is remembered")

        model.onCall = shaped
        reply { p -> listOf(log(p, "auto", "250", AmountChoice.Candidate("a1"))) }
        send("auto 250")
        assertEquals(listOf("masked auto 250"), harness.state.turns)
    }

    // ------------------------------------------------------------------ AI-U02 and R1, R4, R21
    private suspend fun askedAboutTheAuto(): List<HarnessEvent> {
        reply { p ->
            listOf(
                log(p, "dinner", "200", AmountChoice.Candidate(p.amountAt("200"))),
                log(
                    p,
                    "auto",
                    "maange",
                    AmountChoice.NotPaid,
                    CategoryChoice.Existing(Fixture.transport.id),
                    AskBackField(AskTemplate.ASK_PAID_AMOUNT, p.at("auto")..p.at("auto")),
                ),
            )
        }
        return send("dinner 200, auto wale ne 250 maange")
    }

    private fun answer(
        reply: AskReply,
        amountWord: String? = null,
    ) = reply { p -> listOf(Segment(0..p.words.lastIndex, Intent.ANSWER_TO_ASK, SegmentFields.AnswerToAsk(reply, amountWord?.let(p::amountAt)))) }

    @Test fun aiU02_unclearMoneyLeavesTheRowEmptyAndAsksAboutIt() = runTest {
        val events = askedAboutTheAuto()
        val rows = desk.rows()
        assertEquals(listOf(20_000L, null), rows.map { it.amount?.minor })
        val card = events.asked().single()
        assertEquals("How much did you pay for auto?", card.text)
        assertEquals(listOf("₹250"), card.chips.map { it.label })
        assertEquals(rows[1].id, card.rowId)
    }

    @Test fun aiU02_theReplyFillsTheRowUnderTheSameRequestId() = runTest {
        askedAboutTheAuto()
        answer(AskReply.AMOUNT, "220")
        val events = send("220")
        assertEquals(22_000L, desk.rows()[1].amount?.minor)
        assertEquals(listOf("req-1", "req-1"), model.calls.map { it.requestId }, "an ask-back reply is never a new question (PP-D48, R4, R21)")
        assertEquals(AskTemplate.ASK_PAID_AMOUNT, model.inputs[1].pendingAsk?.template)
        assertNull(harness.state.openAsk)
        assertTrue(events.asked().isEmpty())
    }

    @Test fun r1_aRestatedReplyIsAskedOnceMoreAsChipsThenParked() = runTest {
        askedAboutTheAuto()
        answer(AskReply.RESTATED)
        val second = send("auto wale ne 250 maange").asked().single()
        assertNull(second.text, "the second ask is chips only")
        assertEquals(listOf("Paid ₹250", "Paid a different amount", "Didn't pay"), second.chips.map { it.label })

        answer(AskReply.RESTATED)
        val third = send("pata nahi kitna")
        assertTrue(third.asked().isEmpty(), "never a third question")
        assertNull(harness.state.openAsk)
        assertNull(desk.rows()[1].amount, "the row stays grey in the form")
    }

    @Test fun paidWithNoNumberTakesTheOnlyAmountSaid() = runTest {
        askedAboutTheAuto()
        answer(AskReply.PAID_AS_ASKED)
        send("haan paid")
        assertEquals(25_000L, desk.rows()[1].amount?.minor)
    }

    @Test fun notPaidRemovesTheRowWithANote() = runTest {
        askedAboutTheAuto()
        answer(AskReply.NOT_PAID)
        val events = send("nahi diya")
        assertEquals(1, desk.rows().size)
        assertEquals(listOf("Not logged: auto (not paid)."), events.replies())
    }

    @Test fun aNewLogWhileAskingJoinsTheSameFormAndTheAskStaysOpen() = runTest {
        askedAboutTheAuto()
        reply { p -> listOf(log(p, "coffee", "40", AmountChoice.Candidate(p.amountAt("40")))) }
        val events = send("also coffee 40")
        assertEquals(3, desk.rows().size, "R9: same open batch")
        assertEquals("b1", desk.proposed.last().first)
        assertEquals(true, events.filterIsInstance<HarnessEvent.Proposed>().single().joined)
        assertEquals(desk.rows()[1].id, harness.state.openAsk?.rowId)
    }

    @Test fun fc163_anUnrelatedQuestionWhileAskingParksTheAsk() = runTest {
        askedAboutTheAuto()
        reply { p -> listOf(Segment(0..p.words.lastIndex, Intent.QUESTION, SegmentFields.Question(null))) }
        send("how much on food this month")
        assertNull(harness.state.openAsk)
    }

    @Test fun anAskOlderThanTenMinutesIsParked() = runTest {
        askedAboutTheAuto()
        clock.advance(Duration.ofMinutes(11))
        reply { p -> listOf(log(p, "tea", "20", AmountChoice.Candidate("a1"))) }
        send("tea 20")
        assertNull(harness.state.openAsk)
        assertNull(model.inputs.last().pendingAsk)
    }

    // ------------------------------------------------------------------ AI-U03 and R8
    private suspend fun lunchAndAQuestion(): List<HarnessEvent> {
        reply { p ->
            listOf(
                log(p, "lunch", "300", AmountChoice.Candidate(p.amountAt("300"))),
                Segment(p.at("food")..p.lastWord(), Intent.QUESTION, SegmentFields.Question("budget_status_category")),
            )
        }
        return send("lunch 300, food budget kitna bacha")
    }

    private fun PreparedInput.lastWord() = words.lastIndex

    @Test fun fc171_aiU03_theQuestionWaitsUntilTheFormIsSaved() = runTest {
        val events = lunchAndAQuestion()
        assertEquals(HarnessEvent.Waiting("b1"), events.filterIsInstance<HarnessEvent.Waiting>().single())
        assertTrue(answers.asked.isEmpty(), "no answer before Save or Discard")

        desk.batches["b1"] = desk.batches.getValue("b1").copy(status = app.pennypulse.domain.review.BatchStatus.CONFIRMED)
        val after = harness.formClosed("b1", listOf("row-1")).toList()
        assertEquals("budget_status_category", answers.asked.single().question.workflowId)
        assertEquals(listOf("answer to budget_status_category"), after.replies(), "saved: no 'waiting' note")
        assertEquals(listOf("row-1"), harness.state.lastSaved)
        assertEquals(ConversationState.LastWorkflow("budget_status_category", mapOf("period" to "this")), harness.state.lastWorkflow, "kept for a follow-up")
    }

    @Test fun r8_afterTwoMinutesTheQuestionIsAnsweredWithANote() = runTest {
        lunchAndAQuestion()
        val events = harness.waitingDue().toList()
        assertEquals(listOf("This doesn't include the entry waiting to be saved.", "answer to budget_status_category"), events.replies())
        assertEquals(1, answers.asked.single().waitingRows)
    }

    @Test fun r8_theNextMessageAnswersTheWaitingQuestionFirst() = runTest {
        lunchAndAQuestion()
        reply { _ -> listOf() }
        val events = send("thanks")
        assertEquals("answer to budget_status_category", events.replies()[1])
        assertNull(harness.state.waiting)
    }

    // ------------------------------------------------------------------ routing and gates
    @Test fun aQuestionNoWorkflowCoversGetsCantAnswerYetAndThreeChips() = runTest {
        reply { p -> listOf(Segment(0..p.lastWord(), Intent.QUESTION, SegmentFields.Question("weekend_food"))) }
        val replied = send("which weekend did I spend most").filterIsInstance<HarnessEvent.Replied>().single()
        assertEquals("I can't answer that yet.", replied.text)
        assertEquals(3, replied.chips.size)
        assertTrue(answers.asked.isEmpty())
    }

    @Test fun fc175_investmentAdviceGetsTheTemplateRefusalWithNoModelAnswer() = runTest {
        reply { p -> listOf(Segment(0..p.lastWord(), Intent.OUT_OF_SCOPE, SegmentFields.OutOfScope(OutOfScopeKind.ADVICE))) }
        val replied = send("which mutual fund should I buy").filterIsInstance<HarnessEvent.Replied>().single()
        assertTrue(replied.text.startsWith("I can't recommend investments."))
        assertEquals(listOf("How much did I save?"), replied.chips.map { it.label })
    }

    @Test fun fc169_aGreetingNextToALogIsDropped() = runTest {
        reply { p ->
            listOf(Segment(0..1, Intent.CHITCHAT, SegmentFields.None), log(p, "auto", "250", AmountChoice.Candidate(p.amountAt("250"))))
        }
        val events = send("hi penny, auto 250")
        assertTrue(events.replies().isEmpty())
        assertEquals(1, desk.rows().size)
    }

    @Test fun setupAndSettingsWaitForTheirPartAndWriteNothing() = runTest {
        reply { p -> listOf(Segment(0..p.lastWord(), Intent.SETTING, SegmentFields.Setting("theme", "midnight"))) }
        val events = send("switch to dark theme")
        assertEquals(listOf("I can't do that from chat yet."), events.replies())
        assertTrue(desk.proposed.isEmpty())
    }

    @Test fun fc181_r15_aLockedAppNeverCallsTheModel() = runTest {
        val events = harness.handle(UserMessage("auto 250", locked = true)).toList()
        assertEquals(HarnessEvent.Stopped(Stop.AppLocked), events.filterIsInstance<HarnessEvent.Stopped>().single())
        assertTrue(model.calls.isEmpty())
    }

    @Test fun whenTheAllowanceIsUsedNothingLeavesThePhone() = runTest {
        val dec1 = LocalDate.parse("2026-12-01")
        gate = FeatureGate { if (it == FeatureKeys.CLOUD_ALLOWANCE) GateDecision.LimitReached(10, 10, dec1) else GateDecision.Allowed }
        val events = send("auto 250")
        assertEquals(HarnessEvent.Stopped(Stop.LimitReached(10, 10, dec1)), events.filterIsInstance<HarnessEvent.Stopped>().single())
        assertTrue(model.calls.isEmpty())
    }

    @Test fun chatLoggingLockedKeepsRowsOutOfTheForm() = runTest {
        gate = FeatureGate { if (it == FeatureKeys.CHAT_LOGGING) GateDecision.Locked else GateDecision.Allowed }
        reply { p -> listOf(log(p, "auto", "250", AmountChoice.Candidate("a1"))) }
        val events = send("auto 250")
        assertEquals(HarnessEvent.Stopped(Stop.Locked(FeatureKeys.CHAT_LOGGING)), events.filterIsInstance<HarnessEvent.Stopped>().single())
        assertTrue(desk.proposed.isEmpty())
    }

    @Test fun fc185_aCloudFailureStopsWithItsReasonAndFailsTheStep() = runTest {
        model.onCall = {
            it.sink.shaped("{}", "m", emptySet(), 0, 1)
            it.sink.stopped(Stop.Offline)
        }
        model.next = { PennyResult.Err(app.pennypulse.domain.result.PennyError.Unavailable(retryable = true)) }
        val events = send("auto 250")
        assertEquals(HarnessEvent.Stopped(Stop.Offline), events.filterIsInstance<HarnessEvent.Stopped>().single())
        assertTrue(events.any { it is HarnessEvent.StepFailed })
        assertTrue(desk.proposed.isEmpty())
    }

    @Test fun anAccountTheModelNamedIsUsedAndATransferWaitsForItsPart() = runTest {
        reply { p ->
            listOf(
                Segment(
                    0..1,
                    Intent.LOG,
                    SegmentFields.Log(
                        Direction.EXPENSE,
                        AmountChoice.Candidate("a1"),
                        CategoryChoice.Existing(Fixture.food.id),
                        AccountChoice.Existing(Fixture.hdfc.id),
                        date = DateChoice.NotSaid,
                    ),
                ),
                Segment(2..p.lastWord(), Intent.LOG, SegmentFields.Log(Direction.TRANSFER, AmountChoice.Candidate("a2"), CategoryChoice.NoneFits)),
            )
        }
        val events = send("lunch 300 atm 2000")
        assertEquals(Fixture.hdfc.id, desk.rows().single().accountId)
        assertTrue(desk.rows().single().flags.isEmpty(), "a named account is not a guess")
        assertEquals(listOf("I can't do that from chat yet."), events.replies())
    }

    /** P16b part G: idle time no longer ends a chat; only the session ending does (LLD 22 §10.1). */
    @Test fun idleHoursKeepTheTurnsAndANewSessionStartsClean() = runTest {
        model.onCall = { it.sink.shaped("{}", "turn", emptySet(), 0, 1) }
        reply { _ -> listOf() }
        send("hi")
        clock.advance(Duration.ofHours(7))
        send("hi again")
        assertEquals(listOf("turn"), model.calls.last().turns)
        harness.newSession()
        send("hello")
        assertEquals(emptyList(), model.calls.last().turns)
    }

    @Test fun aReopenedChatRebuildsItsLastThreeUserTurns() = runTest {
        reply { _ -> listOf() }
        val old = (1..5).flatMap { n ->
            listOf(
                ChatMessage("u$n", "c1", ChatRole.USER, "question $n", Instant.EPOCH),
                ChatMessage("a$n", "c1", ChatRole.ASSISTANT, "answer $n", Instant.EPOCH),
            )
        }
        harness.restoreSession(old)
        send("and now?")
        assertEquals(listOf("question 3", "question 4", "question 5"), model.calls.last().turns)
    }

    /** LLD 22 §10.3: "rename this chat" is read on the phone (L1): no model, nothing sent. A harness without chats ignores it. */
    @Test fun renamingByChatNeedsChatsToRename() = runTest {
        reply { _ -> listOf() }
        val events = send("rename this chat to Dec plan")
        assertTrue(events.none { it is HarnessEvent.RenameChat }, "this harness has no chat history (the voice harness is the same)")
    }

    // ------------------------------------------------------------------ AI-U06 (part G)
    @Test fun aiU06_setupPartsBecomeOneFormInTheRightOrderAndNothingIsMade() = runTest {
        reply { p ->
            listOf(
                Segment(
                    p.at("food")..p.at("8000"),
                    Intent.SETUP,
                    SegmentFields.Setup(SetupKind.SET_LIMIT, categoryId = Fixture.food.id, amountId = p.amountAt("8000")),
                ),
                Segment(p.at("rest")..p.at("month"), Intent.SETUP, SegmentFields.Setup(SetupKind.COPY_LAST_MONTH)),
                Segment(p.at("add")..p.at("Gym"), Intent.SETUP, SegmentFields.Setup(SetupKind.CREATE_CATEGORY, nameWords = p.at("Gym")..p.at("Gym"))),
            )
        }
        val events = send("food 8000 rest same as last month add Gym")
        val rows = desk.batches.getValue("b1").proposals
        assertEquals(listOf("CreateCategory", "CopyBudgets", "SetLimit"), rows.map { it::class.simpleName })
        assertEquals(HarnessEvent.Proposed(listOf("b1"), 3, joined = false), events.filterIsInstance<HarnessEvent.Proposed>().single())
        assertTrue(events.none { it is HarnessEvent.Replied }, "the form is the answer")
    }

    @Test fun aiU06_setupJoinsTheChatsOpenFormWithALoggedEntry() = runTest {
        reply { p -> listOf(log(p, "auto", "250", AmountChoice.Candidate(p.amountAt("250")))) }
        send("auto 250")
        reply { p ->
            listOf(Segment(p.at("add")..p.at("Gym"), Intent.SETUP, SegmentFields.Setup(SetupKind.CREATE_CATEGORY, nameWords = p.at("Gym")..p.at("Gym"))))
        }
        val events = send("add Gym")
        assertEquals(1, desk.batches.size, "one form for the whole chat while it has room (R9)")
        assertEquals(HarnessEvent.Proposed(listOf("b1"), 1, joined = true), events.filterIsInstance<HarnessEvent.Proposed>().single())
    }

    @Test fun aiU06_setupNeedsItsOwnFeatureKeyAndWritesNothingWithoutIt() = runTest {
        gate = FeatureGate { if (it == FeatureKeys.CHAT_SETUP) GateDecision.Locked else GateDecision.Allowed }
        reply { p ->
            listOf(Segment(p.at("add")..p.at("Gym"), Intent.SETUP, SegmentFields.Setup(SetupKind.CREATE_CATEGORY, nameWords = p.at("Gym")..p.at("Gym"))))
        }
        val events = send("add Gym")
        assertTrue(desk.batches.isEmpty())
        assertTrue(events.contains(HarnessEvent.Stopped(Stop.Locked(FeatureKeys.CHAT_SETUP))))
    }

    // ------------------------------------------------------------------ P13 part H: gates 5 and 6, the live trace, chips
    @Test fun fc180_gate5_aMessageWithNoSignInStopsBeforeAnythingIsPreparedOrSent() = runTest {
        readiness = CloudReadiness.NEEDS_SIGN_IN
        val events = send("auto 250")
        assertEquals(listOf(HarnessEvent.Stopped(Stop.NeedsSignIn), HarnessEvent.Done(0, 0)), events)
        assertTrue(model.calls.isEmpty(), "the model is never asked")
        assertNull(TraceRecorder.fold(events), "no step ran, so there is no trace to show")
    }

    @Test fun gate6_theFirstMessageWaitsForTheCloudNoticeAndNothingIsSent() = runTest {
        readiness = CloudReadiness.NEEDS_NOTICE
        val events = send("auto 250")
        assertEquals(HarnessEvent.Stopped(Stop.NeedsCloudNotice), events.filterIsInstance<HarnessEvent.Stopped>().single())
        assertTrue(events.none { it is HarnessEvent.StepStarted || it is HarnessEvent.Sent })
        assertTrue(model.calls.isEmpty())

        readiness = CloudReadiness.READY
        reply { p -> listOf(log(p, "auto", "250", AmountChoice.Candidate("a1"))) }
        send("auto 250")
        assertEquals(1, model.calls.size, "asked again once the notice is accepted")
    }

    @Test fun theRouteReplyIsTheCloudStepsWhatCameBack() = runTest {
        model.onCall = {
            it.sink.shaped("""{"body":"x"}""", "m", setOf(app.pennypulse.core.ai.privacy.KeptItem.BALANCES), 0, 1)
            it.sink.replied("""{"calls":[{"name":"log"}]}""")
        }
        reply { p -> listOf(log(p, "auto", "250", AmountChoice.Candidate("a1"))) }
        val trace = TraceRecorder.fold(send("auto 250"))!!
        val cloud = trace.steps.single { it.place == app.pennypulse.domain.chat.StepPlace.CLOUD }
        assertEquals("""{"body":"x"}""", cloud.cloud?.sent)
        assertEquals(listOf("BALANCES"), cloud.cloud?.kept)
        assertEquals("""{"calls":[{"name":"log"}]}""", cloud.cloud?.reply)
        assertEquals(1, trace.cloudCalls)
    }

    /** design/ai-trace screen 5: a cut connection is a failed cloud step and then a retry step under the same request id. */
    @Test fun aRetriedCloudCallIsAFailedStepThenARetryStepThatSentTheSameThing() = runTest {
        model.onCall = {
            it.sink.shaped("""{"body":"x"}""", "m", emptySet(), 0, 1)
            clock.advance(Duration.ofSeconds(10))
            it.sink.retried("no_answer")
            clock.advance(Duration.ofMillis(1_200))
        }
        reply { p -> listOf(log(p, "auto", "250", AmountChoice.Candidate("a1"))) }
        val events = send("auto 250")
        assertEquals(1, model.calls.size, "one question, one request id")
        val trace = TraceRecorder.fold(events)!!
        val clouds = trace.steps.filter { it.place == app.pennypulse.domain.chat.StepPlace.CLOUD }
        assertEquals(
            listOf(app.pennypulse.domain.chat.StepStatus.FAILED, app.pennypulse.domain.chat.StepStatus.DONE),
            clouds.map { it.status },
        )
        assertEquals(listOf(false, true), clouds.map { it.retry })
        assertEquals(listOf(10_000L, 1_200L), clouds.map { it.ms }, "real measured times, not made up")
        assertEquals("no_answer", clouds[0].result)
        assertEquals("""{"body":"x"}""", clouds[1].cloud?.sent, "the retry sent the same payload")
        assertEquals(2, trace.cloudCalls)
    }

    @Test fun aSuggestionChipRunsItsWorkflowOnThePhoneWithNoModelEvenWithTheAllowanceUsedUp() = runTest {
        gate = FeatureGate { if (it == FeatureKeys.CLOUD_ALLOWANCE) GateDecision.LimitReached(10, 10, LocalDate.parse("2026-12-01")) else GateDecision.Allowed }
        val events = harness.chip(ChipAction.RunWorkflow("safe_to_spend_today"), "How much can I spend today?").toList()
        assertTrue(model.calls.isEmpty(), "no understanding step, nothing leaves the phone")
        assertEquals("safe_to_spend_today", answers.asked.single().question.workflowId)
        assertEquals(listOf("answer to safe_to_spend_today"), events.replies())
        assertTrue(events.none { it is HarnessEvent.Stopped })
        assertEquals(listOf("route"), TraceRecorder.fold(events)!!.steps.map { it.name })
    }

    @Test fun anAskBackChipFillsTheRowWithNoModelCall() = runTest {
        askedAboutTheAuto()
        val before = model.calls.size
        harness.chip(ChipAction.Paid(app.pennypulse.domain.money.Money(25_000)), "₹250").toList()
        assertEquals(before, model.calls.size, "a chip answer needs no understanding")
        assertEquals(listOf(20_000L, 25_000L), desk.rows().map { it.amount?.minor })
        assertNull(harness.state.openAsk)
    }

    @Test fun didNotPayChipRemovesTheRowAndSaysSo() = runTest {
        askedAboutTheAuto()
        val events = harness.chip(ChipAction.NotPaid, "Didn't pay").toList()
        assertEquals(listOf(20_000L), desk.rows().map { it.amount?.minor })
        assertEquals(1, events.replies().size)
    }

    // ------------------------------------------------------------------ P13 part I: a message the local model understands
    @Test fun onThePhoneTheCloudGatesDoNotStopALog() = runTest {
        onPhone = true
        readiness = CloudReadiness.NEEDS_SIGN_IN
        gate = FeatureGate { if (it == FeatureKeys.CLOUD_ALLOWANCE) GateDecision.LimitReached(10, 10, LocalDate.parse("2026-12-01")) else GateDecision.Allowed }
        model.next = { p -> PennyResult.Ok(Understanding(listOf(log(p, "auto", "250", AmountChoice.Candidate("a1"))), "local model · rules-0.1")) }
        val events = send("auto 250")
        assertTrue(events.none { it is HarnessEvent.Stopped }, "allowance used up and signed out, yet the phone logs it")
        assertEquals(1, desk.batches.size)
        val understand = TraceRecorder.fold(events)!!.steps.single { it.name == "understand" }
        assertEquals(app.pennypulse.domain.chat.StepPlace.PHONE, understand.place, "the trace says This phone")
        assertEquals("local model · rules-0.1", understand.tool)
    }

    @Test fun whenTheLocalModelCannotAnswerAndThereIsNoCloudTheStopSaysSo() = runTest {
        onPhone = true
        model.onCall = { it.sink.stopped(Stop.LocalUnavailable) }
        model.next = { PennyResult.Err(PennyError.Unavailable(retryable = true)) }
        val events = send("auto 250")
        assertEquals(HarnessEvent.Stopped(Stop.LocalUnavailable), events.filterIsInstance<HarnessEvent.Stopped>().single())
        assertTrue(events.none { it is HarnessEvent.Sent }, "nothing left the phone")
    }

    @Test fun al18TwoRapidMessagesEnterTheModelOneAtATime() = runTest {
        val entered = kotlinx.coroutines.CompletableDeferred<Unit>()
        val release = kotlinx.coroutines.CompletableDeferred<Unit>()
        model.onCall = {
            entered.complete(Unit)
            release.await()
        }
        val first = launch { send("How is my budget?") }
        entered.await()
        val second = launch { send("What did I spend?") }
        yield()
        assertEquals(1, model.calls.size)
        release.complete(Unit)
        first.join()
        second.join()
        assertEquals(listOf("How is my budget?", "What did I spend?"), model.inputs.map { it.text })
    }
}
