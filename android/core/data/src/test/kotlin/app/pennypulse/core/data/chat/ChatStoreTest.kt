package app.pennypulse.core.data.chat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.pennypulse.core.data.SeqIds
import app.pennypulse.core.database.PennyDatabase
import app.pennypulse.core.database.chat.ChatDatabase
import app.pennypulse.domain.chat.ChatRetention
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatTitles
import app.pennypulse.domain.chat.CloudDetail
import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.StepStatus
import app.pennypulse.domain.chat.TitleSource
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** LLD 11 §2 and LLD 22 §10 on a real chat.db: sessions, titles, the 2-month rule and delete-all. */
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

    /** P16b part G: idle time never starts a chat by itself; only ending one does, and that writes no row. */
    @Test fun onlyEndingAChatStartsAnother() = runBlocking {
        val first = store.append(ChatRole.USER, "one")
        now = now.plus(Duration.ofHours(30))
        assertEquals(first.conversationId, store.append(ChatRole.USER, "two").conversationId)
        store.startNew()
        assertTrue(store.observeCurrent().first().isEmpty())
        assertEquals(1, store.observeSessions().first().size)
        val third = store.append(ChatRole.USER, "three")
        assertNotEquals(first.conversationId, third.conversationId)
        assertEquals(listOf("three"), store.observeCurrent().first().map { it.text })
        assertTrue(store.open(first.conversationId))
        assertEquals(listOf("one", "two"), store.observeCurrent().first().map { it.text })
        assertNull(db.chatDao().conversation(first.conversationId)!!.endedAt)
        assertEquals(now.toString(), db.chatDao().conversation(third.conversationId)!!.endedAt)
        assertTrue(!store.open("gone"))
    }

    /** P16b Phase 0 Q5-d: the 2 months count from a chat's last message, so a chat goes whole or not at all. */
    @Test fun theTwoMonthRuleCountsFromAChatsLastMessage() = runBlocking {
        val old = store.append(ChatRole.USER, "old chat").conversationId
        store.startNew()
        store.append(ChatRole.USER, "first of the kept chat")
        now = now.plus(Duration.ofDays(30))
        store.append(ChatRole.USER, "used again")
        // A note added to the old chat is not activity.
        store.appendNote(old, "note")
        now = now.plus(Duration.ofDays(31))
        assertEquals(2, ChatRetention(store, clock).run())
        assertEquals(listOf("first of the kept chat", "used again"), store.observeCurrent().first().map { it.text })
        assertNull(db.chatDao().conversation(old))
        now = now.plus(Duration.ofDays(30))
        assertEquals(2, ChatRetention(store, clock).run())
        assertNull(store.currentId.value)
    }

    /** AL-65: memory lines have their own life; removing the chat they came from leaves them. */
    @Test fun al65_theTwoMonthRuleKeepsMemoryLines() = runBlocking {
        val main = PennyDatabase.inMemory(ApplicationProvider.getApplicationContext<Context>())
        try {
            val source = store.append(ChatRole.USER, "Ravi is my friend")
            main.openHelper.writableDatabase.execSQL(
                "INSERT INTO penny_memory VALUES ('mem1', 'person', 'ravi:friend', '{P1} is a friend', '{}', 'active', " +
                    "'${source.id}', 0, 4, '$now', NULL, NULL)",
            )
            now = now.plus(Duration.ofDays(61))
            assertEquals(1, ChatRetention(store, clock).run())
            val kept = main.openHelper.writableDatabase.query("SELECT source_message_id FROM penny_memory").use {
                it.moveToFirst()
                it.getString(0)
            }
            assertEquals(source.id, kept)
        } finally {
            main.close()
        }
    }

    @Test fun aTitleComesFromTheFirstWordsAndTheDateAndAUsersTitleStays() = runBlocking {
        val id = store.append(ChatRole.USER, "how is food?").conversationId
        assertEquals("how is food? · 11 Aug", store.latest()!!.title)
        assertTrue(store.rename(id, "Food overspend · 11 Aug", TitleSource.AUTO))
        assertTrue(store.rename(id, "Dec plan", TitleSource.USER))
        assertTrue(!store.rename(id, "Penny's title", TitleSource.AUTO))
        assertEquals("Dec plan", store.latest()!!.title)
        assertEquals(45, ChatTitles.code("x".repeat(80), LocalDate.parse("2026-11-24"))!!.length)
        assertNull(ChatTitles.code("  ", LocalDate.parse("2026-11-24")))
        assertEquals(44, ChatTitles.clip("a".repeat(43) + "\uD83D\uDE00 and more").length, "an emoji is never cut in half")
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
