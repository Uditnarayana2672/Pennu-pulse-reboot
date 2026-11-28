package app.pennypulse.feature.chat

import app.pennypulse.core.ai.harness.ChatSessionManager
import app.pennypulse.core.data.chat.RoomChatStore
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.OutOfScopeKind
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.review.BatchStatus
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** P16b part G: chat sessions, titles, history and resume (LLD 22 §10.1-§10.5) on the real stores. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChatSessionsTest : ChatViewModelFixture() {
    // ------------------------------------------------------------------ P16b part G: sessions (LLD 22 §10)

    private suspend fun chats() = store.observeSessions().first()

    private fun logs() {
        understand = { p ->
            listOf(Segment(0..1, Intent.LOG, SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate(p.amounts[0].id), CategoryChoice.NoneFits)))
        }
    }

    private suspend fun ChatViewModel.say(message: String, count: Int): List<ChatItem> {
        send(message)
        return await { s -> !s.working && s.items.size >= count && s.items.any { it is ChatItem.User && it.text == message.trim() } }.items
    }

    /** §10.1 row 1: a new process opens a new chat; the old one is in history, marked ended. */
    @Test fun sessions_coldStartOpensANewChatAndKeepsTheOldOne() = runBlocking<Unit> {
        model().say("one", 2)
        val old = store.currentId.value!!
        val restarted = app.pennypulse.core.data.chat.RoomChatStore(chatDb, clock, ids)
        ChatSessionManager(harness(), restarted, restarted, service, clock).start()
        assertEquals(null, restarted.currentId.value)
        assertTrue(restarted.observeCurrent().first().isEmpty())
        assertEquals(old, restarted.observeSessions().first().single().id)
        assertNotNull(chatDb.chatDao().conversation(old)!!.endedAt, "the end nobody saw is filled in at the next start")
    }

    /** §10.1 rows 2 and 7: 30 minutes or more in the background starts a new chat; less keeps the same one. */
    @Test fun sessions_thirtyMinutesInTheBackgroundIsANewChatAndLessIsNot() = runBlocking<Unit> {
        val vm = model()
        vm.say("one", 2)
        val first = store.currentId.value
        sessions.onBackground()
        now = now.plusSeconds(30 * 60 - 1)
        assertTrue(!sessions.onForeground())
        assertEquals(first, store.currentId.value)
        sessions.onBackground()
        now = now.plusSeconds(30 * 60)
        assertTrue(sessions.onForeground())
        assertTrue(!sessions.onForeground(), "asked once per return")
        sessions.newChat()
        assertTrue(vm.await { it.empty }.empty)
        assertNotNull(chatDb.chatDao().conversation(first!!)!!.endedAt)
    }

    /** §10.1 row 4 ("New chat") and §10.2: nothing is saved for a chat nobody writes in. */
    @Test fun sessions_newChatTappedAgainAndAgainSavesNoEmptyChat() = runBlocking<Unit> {
        val vm = model()
        repeat(3) { vm.newChat() }
        sessions.inSession {}
        assertTrue(chats().isEmpty())
        vm.say("one", 2)
        repeat(3) { vm.newChat() }
        vm.await { it.empty }
        sessions.inSession {}
        assertEquals(1, chats().size)
        val rows = chatDb.openHelper.readableDatabase.query("SELECT COUNT(*) FROM chat_conversation").use {
            it.moveToFirst()
            it.getInt(0)
        }
        assertEquals(1, rows)
    }

    /** §10.1 row 5: a voice log stays in the Speak overlay and makes no chat. (Row 3, the voice question, is part J.) */
    @Test fun sessions_aVoiceLogMakesNoChat() = runBlocking<Unit> {
        logs()
        app.pennypulse.core.ai.harness.HarnessVoiceIntake(harness()).submit("lunch 300")
        assertTrue(chats().isEmpty())
        assertEquals(null, store.currentId.value)
    }

    /** §10.1 row 6 and §10.5: a chat opened from history is the same chat again, with the line about today's numbers (AL-38). */
    @Test fun sessions_reopeningFromHistoryResumesItAndExpiresTheUnsavedForm() = runBlocking<Unit> {
        logs()
        val vm = model()
        val form = vm.say("lunch 300", 3).filterIsInstance<ChatItem.Form>().single()
        val old = store.currentId.value!!
        vm.newChat()
        vm.await { it.empty }
        assertEquals(BatchStatus.OPEN, service.observe(form.batchId).first()!!.status, "it expires when the chat is reopened, not before")

        now = now.plusSeconds(86_400)
        vm.history.openChat(old)
        val items = vm.await { s -> s.items.lastOrNull() == ChatItem.NumbersUpdated }.items
        assertEquals("lunch 300", assertIs<ChatItem.User>(items.first()).text)
        assertEquals(1, items.count { it is ChatItem.ExpiredForm })
        assertTrue(items.none { it is ChatItem.Form })
        assertEquals(old, store.currentId.value)
        assertEquals(BatchStatus.EXPIRED, service.observe(form.batchId).first()!!.status)
        assertIs<PennyResult.Err>(service.confirm(form.batchId), "an expired form can't be saved")
        assertEquals(0, db.txnDao().count())

        // The next message joins the same chat, under the line.
        val after = vm.say("coffee 40", items.size + 2)
        assertTrue(after.indexOf(ChatItem.NumbersUpdated) < after.indexOfLast { it is ChatItem.User })
        assertEquals(1, chats().size)
    }

    @Test fun sessions_aSavedFormDoesNotReadAsExpired() = runBlocking<Unit> {
        val food = foodId()
        understand = { p ->
            listOf(Segment(0..1, Intent.LOG, SegmentFields.Log(Direction.EXPENSE, AmountChoice.Candidate(p.amounts[0].id), CategoryChoice.Existing(food))))
        }
        val vm = model()
        val form = vm.say("lunch 300", 3).filterIsInstance<ChatItem.Form>().single()
        vm.save(form.batchId)
        vm.await { s -> s.items.filterIsInstance<ChatItem.Form>().singleOrNull()?.savedCount == 1 }
        val old = store.currentId.value!!
        vm.newChat()
        vm.await { it.empty }
        vm.history.openChat(old)
        assertTrue(vm.await { s -> s.items.lastOrNull() == ChatItem.NumbersUpdated }.items.none { it is ChatItem.ExpiredForm })
    }

    @Test fun sessions_aQuestionPennyAskedReadsAsExpiredWhenTheChatIsReopened() = runBlocking<Unit> {
        val vm = model()
        vm.say("one", 2)
        val old = store.currentId.value!!
        vm.newChat()
        vm.await { it.empty }
        store.appendNote(old, "ask_expired|Which months | should I use?")
        vm.history.openChat(old)
        val items = vm.await { s -> s.items.lastOrNull() == ChatItem.NumbersUpdated }.items
        assertEquals("Which months | should I use?", items.filterIsInstance<ChatItem.ExpiredAsk>().single().question)
    }

    // ---- titles (§10.3)

    @Test fun titles_theFirstMessageNamesTheChatAndLaterOnesDoNot() = runBlocking<Unit> {
        val vm = model()
        vm.say("  how much did I   spend on very many different things this month  ", 2)
        val words = vm.await { it.title != null }.title!!
        assertTrue(words.length <= 45, words)
        assertTrue(words.endsWith("… · 11 Aug"), words)

        vm.newChat()
        vm.await { it.empty }
        logs()
        vm.say("lunch 300", 3)
        vm.await { it.title == "Logged 1 entry · 11 Aug" }
        vm.say("tea 40", 4)
        sessions.inSession {}
        assertEquals("Logged 1 entry · 11 Aug", vm.state.value.title)
    }

    /** AL-64: a title the user set is never changed by Penny. Rename from the header and from history. */
    @Test fun titles_renameFromTheScreenIsCutTo45AndPennyNeverReplacesIt() = runBlocking<Unit> {
        val vm = model()
        vm.say("one", 2)
        val id = store.currentId.value!!
        vm.history.askRename()
        assertEquals(id, vm.await { it.history.renaming != null }.history.renaming!!.id)
        vm.history.rename("A very long name for a chat about food, travel and the December budget")
        val title = vm.await { it.title?.startsWith("A very long") == true }.title!!
        assertEquals(45, title.length)
        assertTrue(title.endsWith("…"))
        assertEquals(app.pennypulse.domain.chat.TitleSource.USER, chats().single().titleSource)
        assertTrue(!store.rename(id, "Penny's idea", app.pennypulse.domain.chat.TitleSource.AUTO))
        assertTrue(!store.rename(id, "   ", app.pennypulse.domain.chat.TitleSource.USER))
        assertEquals(title, chats().single().title)
    }

    @Test fun titles_renameByChatNeedsNoModelAndNoGate() = runBlocking<Unit> {
        decision = GateDecision.Hidden
        val vm = model()
        vm.send("rename this chat to Dec plan")
        val s = vm.await { !it.working && it.title == "Dec plan" && it.items.size >= 2 }
        assertEquals("Renamed this chat to “Dec plan”.", assertIs<ChatItem.Answer>(s.items.last()).text)
        assertEquals(0, calls)
        assertEquals(app.pennypulse.domain.chat.TitleSource.USER, chats().single().titleSource)
    }

    // ---- history (§10.4)

    @Test fun history_isNewestFirstWithAPreviewAndDeleteAsksThenRemovesTheChatAndItsForm() = runBlocking<Unit> {
        logs()
        val vm = model()
        val form = vm.say("lunch 300", 3).filterIsInstance<ChatItem.Form>().single()
        val first = store.currentId.value!!
        vm.newChat()
        vm.await { it.empty }
        now = now.plusSeconds(60)
        understand = { p -> listOf(Segment(0..p.words.lastIndex, Intent.OUT_OF_SCOPE, SegmentFields.OutOfScope(OutOfScopeKind.MOVE_MONEY))) }
        vm.say("send 500 to Ravi", 2)
        vm.history.open()
        val history = vm.await { it.history.open && it.history.chats.size == 2 }.history
        assertEquals(listOf(store.currentId.value, first), history.chats.map { it.id })
        assertEquals("I can't move money. Want me to log it once you've paid?".take(45), history.chats[0].preview!!.take(45))
        assertTrue(history.chats[0].preview!!.length <= 60)

        vm.history.options(first)
        vm.await { it.history.options?.id == first }
        vm.history.askRemove(first)
        vm.await { it.history.removing?.id == first && it.history.options == null }
        assertEquals(2, chats().size, "nothing is deleted before the yes")
        vm.history.remove()
        vm.await { it.history.chats.size == 1 }
        sessions.inSession {}
        assertEquals(BatchStatus.EXPIRED, service.observe(form.batchId).first()!!.status)
    }

    /** Settings → "Delete all chats" happens outside the chat: nothing of a deleted chat may go with the next message. */
    @Test fun history_aChatDeletedElsewhereIsForgottenByTheHarnessToo() = runBlocking<Unit> {
        val vm = model()
        vm.say("one", 2)
        vm.say("two", 4)
        assertEquals(listOf("masked"), sentTurns.last())
        store.deleteAll()
        vm.await { it.empty }
        vm.say("three", 2)
        assertEquals(emptyList(), sentTurns.last())
    }

    @Test fun history_deletingTheOpenChatLeavesAnEmptyOne() = runBlocking<Unit> {
        val vm = model()
        vm.say("one", 2)
        vm.history.askRemove(store.currentId.value!!)
        vm.await { it.history.removing != null }
        vm.history.remove()
        vm.await { it.empty && it.history.chats.isEmpty() }
        assertEquals(null, store.currentId.value)
    }
}
