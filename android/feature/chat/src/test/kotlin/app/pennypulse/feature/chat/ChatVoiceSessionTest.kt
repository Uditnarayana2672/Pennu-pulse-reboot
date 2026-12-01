package app.pennypulse.feature.chat

import app.pennypulse.core.ai.harness.HarnessVoiceIntake
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.voice.VoiceBlock
import app.pennypulse.domain.voice.VoiceIntakeResult
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P16b part J (LLD 22 §13): spoken questions and the chat they open. Invented words; the model is scripted. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChatVoiceSessionTest : ChatViewModelFixture() {
    private fun question(p: PreparedInput) = Segment(p.words.indices.first..p.words.indices.last, Intent.QUESTION, SegmentFields.Question(null))

    private fun log(p: PreparedInput, words: IntRange) =
        Segment(words, Intent.LOG, SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate(p.amounts[0].id), CategoryChoice.NoneFits))

    private suspend fun ChatViewModel.userSaid(text: String) =
        await { s -> !s.working && s.items.any { it is ChatItem.User && it.text == text } }.items

    /** §13: a spoken question opens a new chat, even with one open, as its first message, marked as spoken. */
    @Test fun aSpokenQuestionOpensANewChatWithItsWordsFirst() = runBlocking<Unit> {
        val vm = model()
        vm.send("an earlier message")
        vm.userSaid("an earlier message")
        val earlier = store.currentId.value
        vm.askAloud("why is food so high")
        val items = vm.userSaid("why is food so high")
        assertNotEquals(earlier, store.currentId.value)
        val first = assertIs<ChatItem.User>(items.first { !it.isNotice })
        assertEquals("why is food so high", first.text)
        assertTrue(first.byVoice)
        assertEquals(2, store.observeSessions().first().size)
    }

    /** §13: follow-ups, typed or spoken, stay in that chat. */
    @Test fun followUpsStayInTheSameChat() = runBlocking<Unit> {
        val vm = model()
        vm.askAloud("first spoken question")
        vm.userSaid("first spoken question")
        val chat = store.currentId.value!!
        vm.send("a typed follow-up")
        vm.userSaid("a typed follow-up")
        vm.sendSpoken("a spoken follow-up")
        vm.userSaid("a spoken follow-up")
        assertEquals(chat, store.currentId.value)
        assertEquals(
            listOf("first spoken question", "a typed follow-up", "a spoken follow-up"),
            store.messages(chat).filter { it.role == ChatRole.USER }.map { it.text },
        )
    }

    /** §13: the voice harness answers no question; what it understood goes to the chat, which asks no model to read it again. */
    @Test fun aQuestionFromTheSpeakWindowIsUnderstoodOnce() = runBlocking<Unit> {
        understand = { p -> listOf(question(p)) }
        val heard = HarnessVoiceIntake(harness(handsQuestionsOver = true)).submit("why is food so high")
        val handOver = assertIs<VoiceIntakeResult.Question>(heard).question
        assertEquals("why is food so high", handOver.text)
        assertEquals(1, calls)
        assertNull(store.currentId.value, "the window saves nothing in chat")

        val vm = model()
        vm.askAloud(handOver.text, handOver)
        val items = vm.await { s -> !s.working && s.items.any { it is ChatItem.Answer } }.items
        assertEquals(1, calls, "the chat used what was already understood")
        assertEquals("why is food so high", items.filterIsInstance<ChatItem.User>().single().text)
    }

    /** §13: an entry said with a question goes to the voice form; the question waits to be asked in chat (PP-D42). */
    @Test fun anEntryAndAQuestionGiveAFormAndAWaitingQuestion() = runBlocking<Unit> {
        understand = { p -> listOf(log(p, 0..1), Segment(2..p.words.indices.last, Intent.QUESTION, SegmentFields.Question(null))) }
        val heard = HarnessVoiceIntake(harness(handsQuestionsOver = true)).submit("lunch 200 why is food high")
        val proposed = assertIs<VoiceIntakeResult.Proposed>(heard)
        assertEquals(1, proposed.rows)
        val waiting = assertNotNull(proposed.question)
        assertEquals(listOf(Intent.QUESTION), waiting.understood.segments.map { it.intent }, "the entry isn't proposed twice")
    }

    /** §13: an entry alone stays in the voice form and opens no chat. */
    @Test fun anEntryAloneHandsNothingToChat() = runBlocking<Unit> {
        understand = { p -> listOf(log(p, p.words.indices.first..p.words.indices.last)) }
        val heard = HarnessVoiceIntake(harness(handsQuestionsOver = true)).submit("lunch 200")
        assertNull(assertIs<VoiceIntakeResult.Proposed>(heard).question)
        assertNull(store.currentId.value)
    }

    /** §13, locked: nothing goes to a model, and the words stay on the window with the ask to unlock. */
    @Test fun whileLockedAQuestionAsksToUnlock() = runBlocking<Unit> {
        val heard = HarnessVoiceIntake(harness(handsQuestionsOver = true)) { true }.submit("why is food so high")
        assertEquals(VoiceBlock.APP_LOCKED, assertIs<VoiceIntakeResult.Blocked>(heard).why)
        assertEquals(0, calls)
    }
}
