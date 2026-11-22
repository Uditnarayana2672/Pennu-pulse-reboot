package app.pennypulse.core.data.chat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.database.chat.ChatDatabase
import app.pennypulse.domain.chat.ChatRetention
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.CloudDetail
import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.StepStatus
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** LLD 11 §2 on a real chat.db: conversations, the 6-hour rule, the 2-month rule and delete-all. */
@RunWith(RobolectricTestRunner::class)
class ChatStoreTest {
    private lateinit var db: ChatDatabase
    private var now = Instant.parse("2026-08-11T10:00:00Z")
    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC

        override fun withZone(zone: java.time.ZoneId?) = this

        override fun instant() = now
    }
    private lateinit var store: RoomChatStore

    @Before fun open() {
        db = ChatDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        store = RoomChatStore(db, clock, SeqIds("m"))
    }

    @After fun close() = db.close()

    @Test fun messagesKeepTheirTraceAndChartsAndComeBackInOrder() = runBlocking {
        val trace = Trace(listOf(TraceStep("Fetched budgets", StepPlace.PHONE, "get_budget_status", "8 categories")), 1_800, "a {food_pct}", listOf("Balances"))
        store.append(ChatRole.USER, "how is food?")
        now = now.plusSeconds(2)
        store.append(ChatRole.ASSISTANT, "Food is fine.", trace = trace, visuals = listOf("""{"kind":"STAT"}"""), proposalBatchId = "b1")
        val thread = store.observeCurrent().first()
        assertEquals(listOf(ChatRole.USER, ChatRole.ASSISTANT), thread.map { it.role })
        assertEquals(trace, thread.last().trace)
        assertEquals(listOf("""{"kind":"STAT"}"""), thread.last().visuals)
        assertEquals("b1", thread.last().proposalBatchId)
    }

    /** P13 part H: every step's status, time, data, cloud detail, reasoning and retry mark survive the store. */
    @Test fun theWholeTraceDetailComesBackAsItWasStored() = runBlocking {
        val sent = """{"q":"{RESULT_1}"}"""
        val trace = Trace(
            listOf(
                TraceStep("run", StepPlace.PHONE, "budget_status(period=this)", "2 values", StepStatus.DONE, 38, data = listOf(DataRow("left", "₹700"))),
                TraceStep(
                    "understand",
                    StepPlace.CLOUD,
                    "ai-converse route",
                    "no_answer",
                    StepStatus.FAILED,
                    10_000,
                    cloud = CloudDetail(sent, listOf("BALANCES")),
                ),
                TraceStep(
                    "understand", StepPlace.CLOUD, "ai-converse route", "question", StepStatus.DONE, 1_200,
                    cloud = CloudDetail(sent, listOf("BALANCES"), """{"calls":[]}""", listOf(DataRow("RESULT_1", "₹612")), 9, emptyList()),
                    reasoning = listOf("Look at Food first."),
                    retry = true,
                ),
            ),
            11_400,
            sent,
            listOf("BALANCES"),
        )
        store.append(ChatRole.ASSISTANT, "", trace = trace)
        assertEquals(trace, store.observeCurrent().first().single().trace)
    }

    /** A trace stored before part H (no status, time or detail) reads back as finished steps with nothing more to open. */
    @Test fun aTraceStoredBeforePartHStillReads() {
        val step = """{"name":"prepare","place":"PHONE","tool":"Preparer.prepare","result":"4 words"}"""
        val old = """{"duration_ms":1800,"sent":null,"kept":["Balances"],"steps":[$step]}"""
        val t = TraceJson.decode(old)
        assertEquals(TraceStep("prepare", StepPlace.PHONE, "Preparer.prepare", "4 words", StepStatus.DONE, null), t.steps.single())
        assertEquals(1_800, t.durationMs)
    }

    @Test fun sixHoursIdleOrNewChatStartsAFreshConversation() = runBlocking {
        val first = store.append(ChatRole.USER, "one")
        now = now.plus(Duration.ofHours(5))
        assertEquals(first.conversationId, store.append(ChatRole.USER, "two").conversationId)
        now = now.plus(Duration.ofHours(6)).plusSeconds(1)
        val third = store.append(ChatRole.USER, "three")
        assertNotEquals(first.conversationId, third.conversationId)
        assertEquals(listOf("three"), store.observeCurrent().first().map { it.text })
        now = now.plusSeconds(1)
        store.startNew()
        assertTrue(store.observeCurrent().first().isEmpty())
    }

    @Test fun theTwoMonthRuleDeletesOldMessagesAndTheirEmptyConversations() = runBlocking {
        store.append(ChatRole.USER, "old")
        now = now.plus(Duration.ofDays(30))
        store.append(ChatRole.USER, "recent")
        now = now.plus(Duration.ofDays(31))
        assertEquals(1, ChatRetention(store, clock).run())
        assertEquals(listOf("recent"), store.observeCurrent().first().map { it.text })
    }

    @Test fun deleteAllEmptiesTheChatDatabase() = runBlocking {
        store.append(ChatRole.USER, "one")
        store.deleteAll()
        assertTrue(store.observeCurrent().first().isEmpty())
        assertEquals(
            0,
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM chat_conversation").use {
                it.moveToFirst()
                it.getInt(0)
            },
        )
    }
}
