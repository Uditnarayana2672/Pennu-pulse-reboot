package app.pennypulse.feature.chat

import app.pennypulse.core.ai.context.ConversationWindow
import app.pennypulse.core.ai.harness.ChatSessionManager
import app.pennypulse.core.ai.harness.CloudReadiness
import app.pennypulse.core.ai.harness.ContextSnapshot
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.memory.Summariser
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatSummary
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * P16b part H on the real chat store: when a long chat is summarised, what is sent for it, and what is kept (LLD 22 §9.5). Every
 * name and figure is made up; the ones that must never leave the phone are canaries.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChatWindowTest : ChatViewModelFixture() {
    private val bodies = mutableListOf<JsonObject>()
    private var answer: suspend (JsonObject) -> String? = { written("TOPICS fold ${bodies.size}") }
    private var locked = false
    private var cloud = CloudReadiness.READY

    private fun summariser(): Summariser {
        val context = HarnessContext {
            ContextSnapshot(
                Language.EN,
                LocalDate.now(clock),
                categories = listOf(CategoryOption("food", "Food", false)),
                accounts = listOf(AccountOption("bank", "Canarybank", false)),
                identity = Identity(names = listOf("Canaryname")),
                cloud = cloud,
            )
        }
        return Summariser(store, context, { _, body ->
            bodies += body
            answer(body)
        }, { locked }, ids)
    }

    private fun written(summary: String) = buildJsonObject { put("summary", summary) }.toString()

    private suspend fun say(role: ChatRole, text: String) = store.append(role, text).also { now = now.plusSeconds(1) }

    /** [count] messages, the user's and Penny's in turn, each saying its own number. */
    private suspend fun chat(count: Int, from: Int = 1, padding: String = ""): String {
        (from until from + count).forEach { say(if (it % 2 == 1) ChatRole.USER else ChatRole.ASSISTANT, "line number$it end$padding") }
        return checkNotNull(store.currentId.value)
    }

    private fun sentTexts(body: JsonObject) = body.getValue("messages").jsonArray.map { it.jsonObject.getValue("text").jsonPrimitive.content }

    private suspend fun covered(id: String): String? {
        val upto = store.summary(id)?.uptoMessageId ?: return null
        return store.messages(id).first { it.id == upto }.text.substringBefore(" end")
    }

    private suspend fun verbatim(id: String) =
        ConversationWindow.verbatim(store.messages(id), store.summary(id), null).map { it.text.substringBefore(" end") }

    @Test fun thirtyMessagesFoldTheOldestTwentyAndKeepTheLastTen() = runBlocking<Unit> {
        val id = chat(29)
        summariser().run(id)
        assertTrue(bodies.isEmpty(), "29 messages stay word for word")
        chat(1, from = 30)
        summariser().run(id)
        assertEquals((1..20).map { "line number$it end" }, sentTexts(bodies.single()))
        assertNull(bodies.single()["summary"], "there was nothing to update")
        assertEquals("line number20", covered(id))
        assertEquals((21..30).map { "line number$it" }, verbatim(id))
        assertEquals("TOPICS fold 1", store.summary(id)?.textMasked)
        assertNull(chatDb.chatDao().conversation(id)!!.reflectedAt, "folding isn't reflecting")
    }

    @Test fun sixThousandTokensFoldBeforeThirtyMessagesAndStillKeepTen() = runBlocking<Unit> {
        val long = " word".repeat(400)
        val id = chat(14, padding = long)
        summariser().run(id)
        assertEquals(4, sentTexts(bodies.single()).size)
        assertEquals((5..14).map { "line number$it" }, verbatim(id))
    }

    @Test fun theSecondFoldUpdatesTheSummaryWithTheNextTwenty() = runBlocking<Unit> {
        val id = chat(30)
        summariser().run(id)
        chat(19, from = 31)
        summariser().run(id)
        assertEquals(1, bodies.size, "29 unsummarised messages")
        chat(1, from = 50)
        summariser().run(id)
        assertEquals("TOPICS fold 1", bodies.last().getValue("summary").jsonPrimitive.content)
        assertEquals((21..40).map { "line number$it end" }, sentTexts(bodies.last()))
        assertEquals("TOPICS fold 2", store.summary(id)?.textMasked)
        assertEquals((41..50).map { "line number$it" }, verbatim(id))
    }

    /** AL-63: no reply, and each kind of unusable one, leaves a summary the phone wrote itself. */
    @Test fun aFailedCallLeavesASummaryThePhoneWrites_al63() = runBlocking<Unit> {
        val replies = listOf<String?>(null, "not json", written("I can't do that."), written("TOPICS dinner with {P99}"))
        replies.forEach { reply ->
            store.startNew()
            val id = chat(30)
            answer = { reply }
            summariser().run(id)
            val summary = assertNotNull(store.summary(id), "$reply").textMasked
            assertTrue(summary.startsWith("TOPICS line number1 end; line number3 end"), summary)
            assertTrue("REFS USED last answer: line number20 end" in summary, summary)
            assertFalse("P99" in summary, summary)
            assertEquals("line number20", covered(id))
        }
    }

    @Test fun theFallbackAddsToTheEarlierSummaryAndStaysInsideItsLimit() = runBlocking<Unit> {
        val id = chat(30)
        answer = { written("TOPICS food overspend\nDECISIONS saved a new Food limit\nOPEN check Shopping later") }
        summariser().run(id)
        chat(20, from = 31, padding = " and a fairly long tail of words about the same thing".repeat(3))
        answer = { null }
        summariser().run(id)
        val summary = store.summary(id)!!.textMasked
        assertTrue("food overspend" in summary && "DECISIONS saved a new Food limit" in summary, summary)
        assertTrue("OPEN check Shopping later" in summary && "line number39" in summary, summary)
        assertTrue(summary.length <= 2_400, "${summary.length}")
    }

    @Test fun noCanaryLeavesForASummaryOrIsKeptInIt() = runBlocking<Unit> {
        say(ChatRole.USER, "I'm Canaryname, my salary is 87654 into Canarybank, ring me on 9876543210")
        say(ChatRole.ASSISTANT, "Your balance is ₹55,501.")
        say(ChatRole.USER, "my friend Zeenat and I split dinners")
        val id = chat(27, from = 4)
        val canaries = listOf("Canaryname", "87654", "87,654", "Canarybank", "9876543210", "55,501", "55501", "Zeenat")
        // Both paths: a model that repeats what it was given, then the phone's own fallback.
        answer = { body -> written("TOPICS " + sentTexts(body).take(3).joinToString(" ")) }
        summariser().run(id)
        val sent = bodies.single().toString()
        canaries.forEach { assertFalse(it in sent, "$it left the phone: $sent") }
        val kept = store.summary(id)!!.textMasked
        canaries.forEach { assertFalse(it in kept, "$it is in the stored summary: $kept") }

        chat(20, from = 31)
        answer = { null }
        summariser().run(id)
        val next = bodies.last().toString()
        canaries.forEach { assertFalse(it in next, "$it left the phone with the earlier summary: $next") }
        canaries.forEach { assertFalse(it in store.summary(id)!!.textMasked, it) }
    }

    @Test fun nothingIsFoldedWhileLockedOrBeforeTheCloudMayBeUsed() = runBlocking<Unit> {
        val id = chat(30)
        locked = true
        summariser().run(id)
        locked = false
        cloud = CloudReadiness.NEEDS_SIGN_IN
        summariser().run(id)
        cloud = CloudReadiness.NEEDS_NOTICE
        summariser().run(id)
        assertTrue(bodies.isEmpty())
        assertNull(store.summary(id))

        cloud = CloudReadiness.READY
        answer = {
            locked = true
            written("TOPICS late")
        }
        summariser().run(id)
        assertNull(store.summary(id), "locked while the call was out")
    }

    @Test fun aSlowFoldNeverWritesOverANewerSummaryOrADeletedChat() = runBlocking<Unit> {
        val id = chat(30)
        val last = store.messages(id).last()
        answer = {
            store.saveReflection(id, ChatSummary("TOPICS from reflection", emptyMap()), last.createdAt)
            written("TOPICS slow fold")
        }
        summariser().run(id)
        assertEquals("TOPICS from reflection", store.summary(id)?.textMasked)

        store.startNew()
        val gone = chat(30)
        answer = {
            store.delete(gone)
            written("TOPICS slow fold")
        }
        summariser().run(gone)
        assertNull(store.summary(gone))
    }

    /** A call has to fit the relay's body limit; what doesn't fit waits for the next fold rather than being skipped. */
    @Test fun aBigFoldIsSentInPartsAndSkipsNothing() = runBlocking<Unit> {
        val id = chat(30, padding = " " + "खर्च ".repeat(700))
        summariser().run(id)
        assertTrue(bodies.size > 1, "${bodies.size}")
        bodies.forEach { assertTrue(it.toString().toByteArray().size < 64 * 1024, "${it.toString().toByteArray().size}") }
        val numbers = bodies.flatMap(::sentTexts).map { Regex("number(\\d+)").find(it)!!.groupValues[1].toInt() }
        assertEquals((1..numbers.size).toList(), numbers)
        assertEquals("line number${numbers.size}", covered(id))
    }

    /** Short logs say a figure in the open and, in Penny's reply, hidden. The call must still go, with the figure hidden in both. */
    @Test fun aChatOfShortLogsIsStillSummarisedByTheModel() = runBlocking<Unit> {
        (1..15).forEach {
            say(ChatRole.USER, "chai ${20 + it}")
            say(ChatRole.ASSISTANT, "Logged ₹${20 + it} in Food.")
        }
        val id = store.currentId.value!!
        summariser().run(id)
        val texts = sentTexts(bodies.single())
        assertTrue(texts.none { Regex("(?<![_\\d])(21|35)(?!\\d)").containsMatchIn(it) }, texts.toString())
        assertNotNull(store.summary(id))
    }

    @Test fun eachExchangeIsReportedWithItsChat() = runBlocking<Unit> {
        val told = mutableListOf<String>()
        val manager = ChatSessionManager(harness(), store, store, service, clock, onExchange = told::add)
        manager.inSession { }
        assertTrue(told.isEmpty(), "no chat, nothing to report")
        manager.inSession { say(ChatRole.USER, "hello") }
        assertEquals(listOf(store.currentId.value!!), told)
    }
}
