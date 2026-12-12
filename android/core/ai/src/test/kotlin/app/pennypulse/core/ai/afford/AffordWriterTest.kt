package app.pennypulse.core.ai.afford

import app.pennypulse.core.actions.affordability.AffordHabits
import app.pennypulse.core.actions.affordability.AffordQuery
import app.pennypulse.core.actions.affordability.AffordRunner
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.playbook.AffordParts
import app.pennypulse.core.ai.playbook.AffordReply
import app.pennypulse.core.ai.playbook.PlaybookOutcome
import app.pennypulse.core.ai.privacy.GroundedNumbers
import app.pennypulse.core.ai.response.AnswerBrief
import app.pennypulse.core.ai.response.BriefBuilder
import app.pennypulse.core.ai.response.ComposeContext
import app.pennypulse.core.ai.response.ComposeRequest
import app.pennypulse.core.ai.response.Composed
import app.pennypulse.core.ai.response.Composer
import app.pennypulse.core.ai.response.Polarity
import app.pennypulse.core.ai.response.Shape
import app.pennypulse.core.ai.response.StyleLint
import app.pennypulse.core.ai.tools.AffordLocal
import app.pennypulse.domain.affordability.AffordCase
import app.pennypulse.domain.affordability.AffordFacts
import app.pennypulse.domain.affordability.AffordRequest
import app.pennypulse.domain.affordability.AffordRules
import app.pennypulse.domain.affordability.DialogueSession
import app.pennypulse.domain.affordability.EmiOffer
import app.pennypulse.domain.ai.AmountCandidate
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.behaviour.BehaviourRules
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.Proposal
import app.pennypulse.formats.VisualCodec
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * LLD 24 part G: the writer through the response pipeline (N31, N32), the chart on the report card, and the follow-ups on the open case
 * (N31b, N33, N34). A fake composer stands in for the cloud; the engine, the report and the guards are the real ones.
 */
class AffordWriterTest : AffordFixture() {
    private val sent = mutableListOf<ComposeRequest>()
    private var compose: (ComposeRequest) -> Composed = { Composed.Unavailable("offline") }
    override val writer = AffordWriter(
        Composer { request, _: ComposeContext ->
            sent += request
            compose(request)
        },
    )
    private val case = AffordCase(AffordRequest(amount = 9_000_000L), session = DialogueSession(asksUsed = 3))

    /**
     * The engine's own sentences in the shape's order (lead, why, at most three options, the risk, what changes it), so every number is
     * grounded and the paragraphs are short. A composer that does no more than arrange what it was given.
     */
    private fun echo(request: ComposeRequest, extra: String = ""): Composed.Text {
        val brief = request.brief
        fun short(text: String?) = text?.let { StyleLint.sentences(it).take(2).joinToString(" ") }
        fun of(role: String) = brief.facts.filter { it.role == role }.mapNotNull { short(it.text) }
        val options = of("option").take(3).joinToString("\n") { "• $it" }
        val body = listOfNotNull(of("why").firstOrNull(), options.takeIf { it.isNotBlank() }, of("risk").firstOrNull(), of("change").firstOrNull())
        val text = (listOf("**${brief.headline.text}**") + body + mark).joinToString("\n\n") + extra
        return Composed.Text(text, GroundedNumbers.of(texts = listOf(brief.toJson().toString())))
    }

    private val mark = "This is the plain picture."

    private fun replies() = events.filterIsInstance<HarnessEvent.Replied>()

    @Test fun `AF-E63 offline the phone's own report is the answer, after a draft`() = runTest {
        assertEquals(PlaybookOutcome.Done, play.run(file, request(case), trace))
        assertEquals(1, events.filterIsInstance<HarnessEvent.Draft>().size, events.map { it::class.simpleName }.toString() + steps)
        val reply = replies().single()
        assertTrue(reply.text.isNotBlank())
        assertTrue(reply.visuals.isNotEmpty(), "the chart rides with the report")
    }

    @Test fun `the brief that is sent is the VERDICT shape and holds no money and no name`() = runTest {
        compose = { echo(it) }
        play.run(file, request(case), trace)
        val brief = sent.first().brief
        assertEquals(Shape.VERDICT, brief.shape)
        val json = brief.toJson().toString()
        assertFalse('₹' in json, json)
        assertFalse(Regex("""\d{4,}""").containsMatchIn(json.replace(Regex("""\d{4}-\d{2}-\d{2}"""), "")), json)
        assertTrue(brief.facts.isNotEmpty())
    }

    @Test fun `a composed answer replaces the draft and keeps the chart and the chips`() = runTest {
        compose = { echo(it) }
        play.run(file, request(case), trace)
        val reply = replies().last()
        assertTrue(mark in reply.text, "$steps")
        assertTrue(reply.visuals.isNotEmpty())
        assertTrue(reply.chips.any { it.label == "Tell me more" })
        val spec = assertNotNull(VisualCodec.decode(reply.visuals.first()))
        assertEquals("forecast", spec.variant)
        assertTrue(spec.validate().isEmpty())
        assertTrue(spec.marks.isNotEmpty() || spec.series.any { it.role == "LIMIT" })
    }

    @Test fun `AF-E66 a lead that says the opposite of the engine falls back to the phone's report`() = runTest {
        compose = { request ->
            val opposite = if (request.brief.headline.polarity == Polarity.NEGATIVE) "Yes, you can afford it." else "No, you can't afford it."
            Composed.Text(
                "**$opposite**\n\n${request.brief.facts.mapNotNull {
                    it.text
                }.joinToString(" ")}",
                GroundedNumbers.of(texts = listOf(request.brief.toJson().toString())),
            )
        }
        play.run(file, request(case), trace)
        val reply = replies().last().text
        assertFalse(reply.startsWith("**Yes, you can afford it") || reply.startsWith("**No, you can't afford it"), reply)
        assertTrue(sent.isNotEmpty(), "the writer was asked")
        assertFalse(mark in reply)
    }

    @Test fun `a sentence that tells the person to buy is dropped`() = runTest {
        compose = { echo(it, "\n\nYou should buy it now.") }
        play.run(file, request(case), trace)
        val shown = replies().last().text
        assertTrue(mark in shown, "the rest of the composed answer stays: $shown")
        assertFalse(shown.contains("should buy"))
    }

    @Test fun `a sentence with a number the engine never gave is dropped`() = runTest {
        compose = { echo(it, "\n\nThat is about ₹1,23,456 over the year.") }
        play.run(file, request(case), trace)
        val shown = replies().last().text
        assertTrue(mark in shown, "the rest of the composed answer stays: $shown")
        assertFalse(shown.contains("over the year"))
    }

    @Test fun `a model call never counts twice because it carries the question's own request id`() = runTest {
        val ids = mutableListOf<String>()
        val writer = AffordWriter(
            Composer { _, context: ComposeContext ->
                ids += context.requestId
                Composed.Unavailable("offline")
            },
        )
        val answer = (runner.answer(AffordQuery(case.request, null, case)) as PennyResult.Ok).value
        val parts = AffordReply(texts).parts(AffordLocal(answer, answer.report), Language.EN)
        assertNotNull(parts)
        assertNull(writer.write(answer, parts, Language.EN, false, "q-1", null))
        assertEquals(listOf("q-1"), ids)
    }

    @Test fun `AF-E70 the same question over the same data is not worked out again`() = runTest {
        val query = AffordQuery(case.request, null, case)
        val first = (runner.answer(query) as PennyResult.Ok).value
        val second = (runner.answer(query) as PennyResult.Ok).value
        assertSame(first, second)
        balance += 100_000L
        val third = (runner.answer(query) as PennyResult.Ok).value
        assertTrue(third !== first, "a changed balance is worked out again")
    }

    @Test fun `a follow-up on changed data says the numbers updated`() = runTest {
        play.run(file, request(case, since = -1L), trace)
        assertTrue("afford.numbers" in steps, steps.toString())
        steps.clear()
        val version = (runner.answer(AffordQuery(case.request, null, case)) as PennyResult.Ok).value.state.dataVersion
        play.run(file, request(case, since = version), trace)
        assertFalse("afford.numbers" in steps)
    }

    @Test fun `Tell me more runs read-only with no report shown again, no ask and no proposal`() = runTest {
        val outcome = play.run(file, request(case, tellMore = true), trace)
        assertTrue(outcome !is PlaybookOutcome.AffordAsk)
        assertTrue(events.none { it is HarnessEvent.Draft }, "the report is not shown again")
        assertTrue(events.none { it is HarnessEvent.Proposed })
        assertTrue(proposed.isEmpty())
    }

    @Test fun `the Tell me more chip is hidden when the gate says no`() = runTest {
        play.run(file, request(case, offered = false), trace)
        assertTrue(replies().last().chips.none { it.label == "Tell me more" })
    }

    private suspend fun briefOf(over: AffordFacts = facts()): Pair<AnswerBrief, AffordParts> {
        val own = AffordRunner(
            { PennyResult.Ok(over) },
            { AffordRules() },
            { BehaviourRules() },
            AffordHabits.NONE,
            clock,
        )
        val answer = (own.answer(AffordQuery(case.request, null, case)) as PennyResult.Ok).value
        val parts =
            assertNotNull(
                AffordReply(texts).parts(AffordLocal(answer, answer.report), Language.EN),
            )
        val brief = BriefBuilder.build(AffordBrief.input(answer, parts, Language.EN, true))
        return brief to parts
    }

    @Test fun `s12 examples 1 and 3 the brief carries the waterfall, the full date, every option, the risk line and what changes it`() = runTest {
        val (brief, parts) = briefOf()
        val roles = brief.facts.groupBy { it.role }
        assertTrue(parts.verdict.contains("fits from"), parts.verdict)
        assertTrue(roles["why"].orEmpty().any { it.text!!.startsWith("You have") }, "the waterfall: ${roles["why"]}")
        assertEquals(parts.options!!.lines().size, roles["option"].orEmpty().size, "every option")
        assertTrue(roles["risk"].orEmpty().single().text!!.contains("late"), "the risk line")
        assertTrue(roles["change"].orEmpty().isNotEmpty())
        assertEquals(parts.chips.map { it.label }.take(3), brief.followups)
        assertNotNull(brief.basis, "grade B says why")
        assertTrue(brief.mustInclude.isNotEmpty())
        assertEquals(Shape.VERDICT, brief.shape)
    }

    @Test fun `s12 example 3 a category running over plan is named in the why`() = runTest {
        val over = facts().let { f ->
            f.copy(categories = f.categories.map { if (it.id == "living") it.copy(spentCurrent = 1_300_000L) else it })
        }
        val (brief, _) = briefOf(over)
        assertTrue(brief.facts.any { it.role == "why" && it.text!!.contains("Living") }, brief.facts.map { it.text }.toString())
    }

    private fun input(text: String, vararg amounts: Long) = PreparedInput(
        text,
        Language.EN,
        emptyList(),
        today,
        amounts = amounts.mapIndexed { i, a -> AmountCandidate("a$i", Money(a), 0..0) },
    )

    private fun session(emi: EmiOffer? = null, cuts: Boolean = false) = AffordSession(
        if (cuts) case.copy(session = case.session.copy(cuts = emptyList())) else case,
        "q-1",
        1L,
        emi,
    )

    @Test fun `AF-E68 what if 40k changes the amount of the same case, with the old offer left out`() {
        val follow = AffordFollowUps.parse("what if 40k?", input("what if 40k?", 4_000_000L), session())
        val change = assertIs<AffordFollow.Change>(follow)
        assertEquals(4_000_000L, change.case.request.amount)
        assertEquals(case.session, change.case.session)
    }

    @Test fun `a message with no amount, or the same amount, is not a follow-up`() {
        assertNull(AffordFollowUps.parse("what if", input("what if"), session()))
        assertNull(AffordFollowUps.parse("what if 90000", input("what if 90000", 9_000_000L), session()))
        assertNull(AffordFollowUps.parse("how is my food spending", input("how is my food spending"), session()))
    }

    @Test fun `I took the EMI needs an offer to take, tell me more is always read`() {
        val offer = EmiOffer("o1", 6, monthlyMinor = 782_500L)
        assertNull(AffordFollowUps.parse("I took the EMI", input("I took the EMI"), session()))
        assertEquals(AffordFollow.TookEmi, AffordFollowUps.parse("I took the EMI", input("I took the EMI"), session(offer)))
        assertEquals(AffordFollow.TellMore, AffordFollowUps.parse("tell me more", input("tell me more"), session()))
        assertEquals(AffordFollow.TellMore, AffordFollowUps.parse(AffordWords.tellMore(Language.HI), input("x"), session()))
        assertEquals(AffordFollow.TookEmi, AffordFollowUps.parse(AffordWords.tookEmi(Language.HINGLISH), input("x"), session(offer)))
    }

    @Test fun `show without cuts takes the cuts out of the case`() {
        val change = assertIs<AffordFollow.Change>(AffordFollowUps.parse("show without cuts", input("show without cuts"), session(cuts = true)))
        assertNull(change.case.session.cuts)
        assertNull(AffordFollowUps.parse("show without cuts", input("show without cuts"), session()), "nothing to take out")
    }

    @Test fun `the EMI the person took becomes the Debt form, pre-filled, for the review form`() {
        val offer = EmiOffer("o1", 6, monthlyMinor = 782_500L, firstEmiOn = today.plusDays(31))
        val row = FactProposals.tookEmi(session(offer), Language.EN) { "row-9" }
        val create = assertIs<Proposal.CreateCategory>(row)
        val debt = assertNotNull(create.debt)
        assertEquals("7825", debt.amount)
        assertEquals("6", debt.emisLeft)
        assertEquals("3", debt.dueDay)
        assertNull(FactProposals.tookEmi(session(), Language.EN) { "row-9" })
    }
}
