package app.pennypulse.feature.chat

import app.pennypulse.core.ai.harness.CloudReadiness
import app.pennypulse.core.ai.harness.ContextSnapshot
import app.pennypulse.core.ai.harness.HarnessContext
import app.pennypulse.core.ai.memory.ReflectionModel
import app.pennypulse.core.ai.memory.Reflector
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.TitleSource
import app.pennypulse.domain.memory.AdviceEntry
import app.pennypulse.domain.memory.AdviceSource
import app.pennypulse.domain.memory.MemoryKind
import app.pennypulse.domain.memory.MemoryLine
import app.pennypulse.domain.memory.MemoryStatus
import app.pennypulse.domain.memory.MemoryValue
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.review.PreferenceKind
import app.pennypulse.domain.review.Proposal
import app.pennypulse.domain.review.ProposalOrigin
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * P16b part I on the real stores: session-end reflection, the memory notices, forgetting and the advice log (LLD 22 §11, §19.4).
 * Every name and figure is made up; the ones that must never leave the phone are canaries.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ChatMemoryTest : ChatViewModelFixture() {
    private val bodies = mutableListOf<String>()
    private var answer: (JsonObject) -> String? = { """{"title":"","summary":"","memories":[]}""" }
    private var locked = false
    private var cloud = CloudReadiness.READY

    private fun reflector(): Reflector {
        val context = HarnessContext {
            val known = remembered().lines()
            ContextSnapshot(
                Language.EN,
                LocalDate.now(clock),
                categories = listOf(CategoryOption("food", "Food", false), CategoryOption("clothes", "Clothes", false)),
                accounts = listOf(AccountOption("bank", "Canarybank", false)),
                identity = Identity(
                    names = listOf("Canaryname"),
                    people = known.flatMap { l -> l.values.filterKeys { it.startsWith("P") }.values.mapNotNull { it.text } },
                    privateAmounts = known.flatMap { it.privateAmounts },
                ),
                cloud = cloud,
            )
        }
        val model = ReflectionModel { _, body ->
            bodies += body.toString()
            answer(body)
        }
        return Reflector(store, remembered(), context, model, { locked }, clock, ids)
    }

    /** One ended chat with [said] from the user, a Penny answer between them. */
    private suspend fun endedChat(vararg said: String): String {
        said.forEach {
            store.append(ChatRole.USER, it)
            now = now.plusSeconds(1)
            store.append(ChatRole.ASSISTANT, "Noted. Your balance is ₹55,501.")
            now = now.plusSeconds(1)
        }
        val id = store.currentId.value!!
        store.startNew()
        return id
    }

    /** The id and masked text of the user message holding [words], as the model saw it. */
    private fun seen(body: JsonObject, words: String): Pair<String, String> {
        val message = body.getValue("messages").jsonArray.map { it.jsonObject }.first { words in it.getValue("text").jsonPrimitive.content }
        return message.getValue("id").jsonPrimitive.content to message.getValue("text").jsonPrimitive.content
    }

    private fun placeholder(text: String, pattern: String) = Regex("\\{$pattern\\}").find(text)!!.value

    private fun candidate(kind: String, key: String, text: String, message: String, quote: String, extra: String = "") =
        """{"kind":"$kind","key":"$key","text":"$text","evidence":{"message":"$message","quote":"$quote"}$extra}"""

    private fun reply(vararg memories: String, title: String = "", summary: String = "") =
        """{"title":"$title","summary":"$summary","memories":[${memories.joinToString(",")}]}"""

    /** "chai 21" and Penny's "Logged ₹21" in the same chat: the figure is hidden in both, and the chat is still learned from. */
    @Test fun aChatWithShortLogsIsStillReflectedOn() = runBlocking<Unit> {
        store.append(ChatRole.USER, "chai 21")
        now = now.plusSeconds(1)
        store.append(ChatRole.ASSISTANT, "Logged ₹21 in Food.")
        now = now.plusSeconds(1)
        endedChat("my friend Zeenat and I split dinners, 21 each")
        answer = { body ->
            val (id, text) = seen(body, "split dinners")
            val friend = placeholder(text, "P[0-9]+")
            reply(candidate("person", friend, "$friend is my friend", id, "my friend $friend and I split dinners"))
        }
        reflector().run()
        assertEquals(1, bodies.size, "the call went")
        assertFalse(Regex("(?<![_0-9])21(?![0-9])").containsMatchIn(bodies.single().substringAfter("\"messages\"")), bodies.single())
        assertEquals(listOf("Zeenat is my friend"), remembered().lines().map { it.text })
    }

    @Test fun reflectionSendsNoCanariesAndSavesWhatTheUserSaid_al30_al31() = runBlocking<Unit> {
        val chat = endedChat(
            "I'm Canaryname, my salary is 87654 into Canarybank, ring me on 9876543210",
            "my friend Zeenat and I split dinners",
            "I want a cycle by March, 12000",
        )
        answer = { body ->
            val (friendId, friend) = seen(body, "split dinners")
            val person = placeholder(friend, "P\\d+")
            val (goalId, goal) = seen(body, "cycle by March")
            val amount = placeholder(goal, "G\\.\\d+")
            reply(
                candidate("person", person, "$person is a friend, splits dinners", friendId, "friend $person and I split dinners", ""","relation":"friend""""),
                candidate("goal", "cycle", "A cycle by March, $amount", goalId, "cycle by March, $amount"),
                title = "Dinners with $person",
                summary = "TOPICS dinners with $person; goal $amount",
            )
        }
        reflector().run()

        val sent = bodies.single()
        for (canary in listOf("Canaryname", "87654", "Canarybank", "9876543210", "Zeenat", "12000", "12,000", "55,501", "55501")) {
            assertFalse(canary in sent, "$canary left the phone: $sent")
        }
        assertTrue("{USER_NAME}" in sent, sent)
        val lines = remembered().lines().associateBy { it.kind }
        assertEquals("Zeenat is a friend, splits dinners", lines.getValue(MemoryKind.PERSON).text)
        assertEquals(MemoryStatus.ACTIVE, lines.getValue(MemoryKind.PERSON).status)
        assertEquals("A cycle by March, ₹12,000", lines.getValue(MemoryKind.GOAL).text)
        assertEquals(MemoryStatus.PROPOSED, lines.getValue(MemoryKind.GOAL).status, "a goal asks first")
        val source = store.messages(chat).first { it.id == lines.getValue(MemoryKind.PERSON).sourceMessageId }
        assertEquals(ChatRole.USER, source.role)
        assertEquals("Dinners with Zeenat", store.latest()!!.title)
        val summary = store.summary(chat)!!
        for (canary in listOf("Zeenat", "12000", "12,000", "Canaryname")) assertFalse(canary in summary.textMasked, summary.textMasked)
        assertEquals("Zeenat", summary.values.values.mapNotNull { it.text }.single())
        assertTrue(store.awaitingReflection().isEmpty())
    }

    /** AL-37: offline, the chat waits and is reflected on at a later start. */
    @Test fun al37_aReflectionThatCantRunWaitsForALaterStart() = runBlocking<Unit> {
        endedChat("kapda means clothes", "I like to log at night")
        answer = { null }
        reflector().run()
        assertEquals(1, store.awaitingReflection().size)
        answer = { body ->
            val (id, text) = seen(body, "kapda")
            reply(candidate("category_meaning", "kapda", "kapda means clothes", id, text))
        }
        reflector().run()
        assertTrue(store.awaitingReflection().isEmpty())
        assertEquals("kapda means clothes", remembered().lines().single().text)
    }

    @Test fun itNeverRunsWhileLockedOrBeforeSignInAndGivesUpAfterSevenDays() = runBlocking<Unit> {
        endedChat("my rent goes out on the 1st", "I pay it myself")
        locked = true
        reflector().run()
        locked = false
        cloud = CloudReadiness.NEEDS_NOTICE
        reflector().run()
        assertTrue(bodies.isEmpty())
        assertEquals(1, store.awaitingReflection().size)
        cloud = CloudReadiness.READY
        now = now.plusSeconds(8 * 86_400L)
        reflector().run()
        assertTrue(bodies.isEmpty() && store.awaitingReflection().isEmpty())
    }

    @Test fun aChatWithNothingAboutTheUserCostsNoCall() = runBlocking<Unit> {
        endedChat("lunch 300")
        endedChat("coffee 40", "tea 20")
        reflector().run()
        assertTrue(bodies.isEmpty() && store.awaitingReflection().isEmpty())
    }

    @Test fun theOpenChatWaitsAndAResumedOneSendsOnlyWhatIsNew() = runBlocking<Unit> {
        val old = endedChat("I split dinners often", "I like short answers")
        reflector().run()
        store.open(old)
        store.append(ChatRole.USER, "my rent goes out on the 1st")
        reflector().run()
        assertEquals(1, bodies.size, "the open chat is not over")
        store.append(ChatRole.USER, "and I pay it by hand")
        store.startNew()
        reflector().run()
        assertEquals(2, bodies.size)
        assertFalse("split dinners" in bodies.last(), bodies.last())
        assertTrue("rent goes out" in bodies.last())
    }

    /** AL-64: a title the user set stays after reflection. */
    @Test fun al64_aUsersTitleIsKeptByReflection() = runBlocking<Unit> {
        val chat = endedChat("my rent goes out on the 1st", "I pay it myself")
        store.rename(chat, "Dec plan", TitleSource.USER)
        answer = { reply(title = "Rent chat") }
        reflector().run()
        assertEquals("Dec plan", store.latest()!!.title)
    }

    /** AL-34 and AL-36: a newer statement replaces the old line; a sensitive one is never saved. */
    @Test fun al34_al36_aNewerStatementReplacesAndASensitiveOneIsDropped() = runBlocking<Unit> {
        endedChat("my rent goes out on the 1st", "I pay it myself")
        answer = { body ->
            val (id, text) = seen(body, "rent goes out")
            reply(candidate("routine", "rent", "Rent goes out on the 1st", id, text.removePrefix("my ")))
        }
        reflector().run()
        now = now.plusSeconds(60)
        endedChat("my rent goes out on the 3rd now", "my father is in hospital")
        answer = { body ->
            val (rentId, _) = seen(body, "on the 3rd")
            val (sickId, sick) = seen(body, "hospital")
            reply(
                candidate("routine", "rent", "Rent goes out on the 3rd", rentId, "rent goes out on the 3rd"),
                candidate("routine", "hospital", "Father is in hospital", sickId, sick),
            )
        }
        reflector().run()
        assertEquals(listOf("Rent goes out on the 3rd"), remembered().lines().map { it.text })
    }

    @Test fun nothingIsLearnedFromAChatDeletedWhileTheCallWasOut() = runBlocking<Unit> {
        val chat = endedChat("kapda means clothes", "I like to log at night")
        answer = { body ->
            runBlocking { store.delete(chat) }
            val (id, text) = seen(body, "kapda")
            reply(candidate("category_meaning", "kapda", "kapda means clothes", id, text))
        }
        reflector().run()
        assertTrue(remembered().lines().isEmpty())
    }

    /** AL-39: very long messages are trimmed to fit the call; the newest are the ones kept. */
    @Test fun al39_aVeryLongChatKeepsItsNewestMessagesWithinTheSizeLimit() = runBlocking<Unit> {
        endedChat(*(1..30).map { "मेरा message number$it " + "खर्च ".repeat(900) }.toTypedArray())
        reflector().run()
        val sent = bodies.single()
        assertTrue(sent.toByteArray(Charsets.UTF_8).size < 64 * 1024, "${sent.toByteArray(Charsets.UTF_8).size}")
        assertTrue("number30 " in sent)
        assertFalse("number1 " in sent)
    }

    // ------------------------------------------------------------------ notices, forgetting, advice

    private fun line(id: String, kind: MemoryKind, text: String, status: MemoryStatus = MemoryStatus.ACTIVE) =
        MemoryLine(id, kind, id, text, emptyMap(), status, "m", 0, 1, now)

    /** LLD 22 §11.3: "Penny remembered N things" once, and a goal asked once. */
    @Test fun theNextChatSaysWhatWasRememberedOnceAndAsksAboutAGoalOnce() = runBlocking<Unit> {
        val memory = remembered()
        memory.save(line("a", MemoryKind.ROUTINE, "Rent on the 1st"))
        memory.save(line("b", MemoryKind.PREFERENCE, "Short answers"))
        memory.save(line("g", MemoryKind.GOAL, "A cycle by March", MemoryStatus.PROPOSED))
        val vm = model()
        val first = vm.await { it.notices.remembered == 2 && it.notices.goal != null }
        assertEquals(listOf("remembered", "goal-ask"), first.items.map { it.key })
        vm.memories.keepGoal()
        vm.await { it.notices.goal == null }
        withTimeoutOrFail { memory.lines().first { it.id == "g" }.status == MemoryStatus.ACTIVE }
        vm.say("one", 2)
        vm.newChat()
        val next = vm.await { it.empty }
        assertEquals(0, next.notices.remembered, "said once")
        assertNull(next.notices.goal)
    }

    @Test fun aGoalLeftUnansweredIsNotAskedAgainAndNotKept() = runBlocking<Unit> {
        val memory = remembered()
        memory.save(line("g", MemoryKind.GOAL, "A cycle by March", MemoryStatus.PROPOSED))
        val vm = model()
        vm.await { it.notices.goal != null }
        vm.say("one", 3)
        vm.newChat()
        withTimeoutOrFail { memory.lines().isEmpty() }
        assertNull(vm.await { it.empty }.notices.goal)
    }

    /** AL-33: "forget everything about me" asks first; the yes clears memory, the advice log and the learned words. */
    @Test fun al33_forgetEverythingWaitsForTheYes() = runBlocking<Unit> {
        val memory = remembered()
        val words = app.pennypulse.core.data.review.RoomLearnedPreferences(db, clock, ids)
        memory.save(line("a", MemoryKind.ROUTINE, "Rent on the 1st"))
        memory.addAdvice(AdviceEntry("x", "Copied", emptyMap(), "plan_budget", AdviceSource.PROPOSAL, LocalDate.now(clock), null, null))
        words.record(PreferenceKind.WORD_TO_CATEGORY, "rapido", foodId())
        val vm = model()
        vm.send("forget everything about me")
        vm.await { it.notices.forgetAll != null && !it.working }
        vm.memories.keepEverything()
        vm.await { it.notices.forgetAll == null }
        assertEquals(1, memory.lines().size)
        vm.send("forget everything about me")
        vm.await { it.notices.forgetAll != null && !it.working }
        vm.memories.forgetEverything()
        vm.await { s -> s.items.filterIsInstance<ChatItem.Answer>().any { it.text == "I've forgotten everything about you." } }
        assertTrue(memory.lines().isEmpty() && memory.advice().isEmpty() && words.observeAll().first().isEmpty())
        assertEquals(0, calls, "no model was called")
    }

    @Test fun forgetOneByNameAndWhatDoYouKnowAreAnsweredOnThePhone() = runBlocking<Unit> {
        val memory = remembered()
        memory.save(
            line("p", MemoryKind.PERSON, "{P1} is a friend").copy(key = "zeenat:friend", values = mapOf("P1" to MemoryValue(text = "Zeenat"))),
        )
        memory.save(line("r", MemoryKind.ROUTINE, "Rent on the 1st"))
        val vm = model()
        suspend fun answerTo(message: String, start: String): ChatItem.Answer {
            vm.send(message)
            return vm.await { s -> !s.working && s.items.any { it is ChatItem.Answer && it.text.startsWith(start) } }
                .items.filterIsInstance<ChatItem.Answer>().last()
        }
        val about = answerTo("what do you know about me?", "Here is what I remember:")
        assertTrue("• Zeenat is a friend" in about.text && "• Rent on the 1st" in about.text, about.text)
        assertEquals("See", about.chips.single().label)
        val gone = answerTo("forget Zeenat", "Forgotten:")
        assertEquals("Forgotten: Zeenat is a friend", gone.text)
        assertEquals(listOf("r"), memory.lines().map { it.id })
        assertEquals(0, calls)
    }

    /** LLD 22 §11.4: advice the user saved is logged with what they actually saved, and code adds how it went afterwards. */
    @Test fun savedAdviceIsLoggedAndItsOutcomeWorkedOutWhenThePeriodEnds() = runBlocking<Unit> {
        val book = adviceBook()
        val food = foodId()
        val row = Proposal.SetLimit("row1", food, Money(900_000))
        val batch = intake.propose(ProposalOrigin.NL_TEXT, null, listOf(row)).single()
        book.accepted(service.observe(batch).first()!!, "plan_budget", mapOf(food to "Food"))
        val entry = remembered().advice().single()
        assertEquals("Food limit set to ₹9,000", entry.text)
        assertEquals(food, entry.categoryId)
        assertNotNull(entry.periodId)
        book.addOutcomes()
        assertNull(remembered().advice().single().outcome, "the period isn't over")
        now = now.plusSeconds(62 * 86_400L)
        book.addOutcomes()
        assertNotNull(remembered().advice().single().outcome)
    }

    @Test fun theStoreKeepsFortyLinesAndDropsTheLeastRecentlyUsed() = runBlocking<Unit> {
        val memory = remembered()
        (1..40).forEach {
            now = now.plusSeconds(1)
            memory.save(line("l$it", MemoryKind.ROUTINE, "line $it"))
        }
        now = now.plusSeconds(1)
        memory.markUsed(listOf("l1"))
        now = now.plusSeconds(1)
        memory.save(line("l41", MemoryKind.ROUTINE, "line 41"))
        val kept = memory.lines().map { it.id }.toSet()
        assertEquals(40, kept.size)
        assertTrue("l1" in kept && "l41" in kept && "l2" !in kept)
    }

    private suspend fun withTimeoutOrFail(done: suspend () -> Boolean) = kotlinx.coroutines.withTimeout(10_000) {
        while (!done()) kotlinx.coroutines.delay(20)
    }

    private suspend fun ChatViewModel.say(message: String, count: Int): List<ChatItem> {
        send(message)
        return await { s -> !s.working && s.items.size >= count && s.items.any { it is ChatItem.User && it.text == message } }.items
    }
}
