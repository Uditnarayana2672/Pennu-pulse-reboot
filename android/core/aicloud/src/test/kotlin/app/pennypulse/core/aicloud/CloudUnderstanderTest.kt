package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.prepare.WorkflowCard
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.domain.ai.AccountChoice
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.EntryOption
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.OutOfScopeKind
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.money.Money
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test

/** P13 part E1: what the route request carries, what never leaves, and how the model's calls become an Understanding. */
class CloudUnderstanderTest {
    private val kit = CloudKit()
    private val today = LocalDate.parse("2026-11-22")
    private val food = CategoryOption("c-food", "Food", income = false)

    private fun input(
        text: String,
        language: Language = Language.EN,
        workflows: List<WorkflowCard> = emptyList(),
    ): PreparedInput =
        Preparer.prepare(
            PrepareRequest(
                text = text,
                language = language,
                today = today,
                categories = listOf(food, CategoryOption("c-salary", "Salary", income = true)),
                accounts = listOf(AccountOption("acc-hdfc", "HDFC", isDefault = true)),
                recentEntries = listOf(EntryOption("e1", Money(45_000), "c-food", today, "dinner with Canaryname")),
                workflows = workflows,
            ),
        )

    private suspend fun understand(
        text: String,
        reply: String,
        sink: RecordingSink = RecordingSink(),
        language: Language = Language.EN,
        http: Scripted = Scripted(kit.answer(reply)),
    ): Pair<PennyResult<Understanding>, Scripted> {
        val r = CloudUnderstander(kit.converse(http), kit.call(sink), kit.clock, AppVersion("1.2.3")).understand(input(text, language))
        return r to http
    }

    private fun calls(vararg c: Pair<String, String>) =
        Json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            kotlinx.serialization.json.buildJsonObject {
                put(
                    "calls",
                    JsonArray(
                        c.map { (name, args) ->
                            kotlinx.serialization.json.JsonObject(
                                mapOf("name" to kotlinx.serialization.json.JsonPrimitive(name), "arguments" to kotlinx.serialization.json.JsonPrimitive(args)),
                            )
                        },
                    ),
                )
            },
        )

    private fun ok(r: PennyResult<Understanding>) = assertIs<PennyResult.Ok<Understanding>>(r).value

    @Test fun al03CloudMatchConfidenceFollowsItsQuestionSegment() = runTest {
        val reply = calls("answer_question" to """{"words":[0,2],"workflow":"overspend_why","match":"medium"}""")
        val (result, _) = understand("why so much", reply)
        val question = assertIs<SegmentFields.Question>(ok(result).segments.single().fields)
        assertEquals(650, question.matchConfidence?.permille)
    }

    // ------------------------------------------------------------------ P18: a debt said in chat
    @Test fun aDebtSetupCallBecomesSetupFieldsThatOnlyPointAtWhatThePhoneFound() = runTest {
        val reply = calls(
            "setup" to
                """{"words":[0,6],"kind":"create_category","name_words":[0,1],"bucket":"DEBT","debt_type":"emi","amount":"a1","emis_left":"a2","due_day":"a3","counterparty_words":[2,2]}""",
        )
        val (result, _) = understand("bike loan 4200 a month 14 left 5th", reply)
        val setup = assertIs<SegmentFields.Setup>(ok(result).segments.single().fields)
        assertEquals(app.pennypulse.domain.model.Bucket.DEBT, setup.bucket)
        assertEquals(app.pennypulse.domain.debt.DebtType.EMI, setup.debtType)
        assertEquals(listOf("a1", "a2", "a3"), listOf(setup.amountId, setup.emisLeftId, setup.dueDayId))
        assertEquals(2..2, setup.counterpartyWords)
    }

    @Test fun aDebtCallWithAnUnknownDebtTypeOrBucketIsUnclearNotAGuess() = runTest {
        for (bad in listOf(""""debt_type":"mortgage"""", """"bucket":"FUTURE"""")) {
            val reply = calls("setup" to """{"words":[0,2],"kind":"create_category",$bad}""")
            val (result, _) = understand("bike loan 4200", reply)
            assertEquals(Intent.UNCLEAR, ok(result).segments.single().intent, bad)
        }
    }

    @Test fun aWrittenCalendarDayIsOfferedAsADateRangeIdAndOldRequestsStayAsTheyWere() = runTest {
        val (_, withDate) = understand("borrowed 20000 pay back by 15 Jan", calls())
        val body = Json.parseToJsonElement(withDate.bodies.single()).jsonObject["body"]!!.jsonObject
        assertEquals("""[{"id":"r1","words":[5,6]}]""", body["date_ranges"].toString())
        val (_, plain) = understand("lunch 300", calls())
        assertFalse("date_ranges" in Json.parseToJsonElement(plain.bodies.single()).jsonObject["body"]!!.jsonObject)
    }

    @Test fun theCounterpartysNameNeverReachesTheModelUnmaskedAndComesBackFromTheUsersOwnWords() = runTest {
        val texts = listOf(
            "borrowed 20000 from Asha pay back by 15 Jan" to Language.EN,
            "Asha se 20000 udhaar liya" to Language.HINGLISH,
            "owe asha 20000" to Language.EN,
        )
        for ((text, language) in texts) {
            val (result, http) = understand(
                text,
                calls(
                    "setup" to """{"words":[0,6],"kind":"create_category","debt_type":"borrowed","counterparty_words":[3,3]}""",
                ),
                language = language,
            )
            val sent = http.bodies.single()
            assertFalse(sent.contains("Asha", ignoreCase = true), "$text: the name was sent: $sent")
            val words = Json.parseToJsonElement(sent).jsonObject["body"]!!.jsonObject["words"]!!.jsonArray.map { it.jsonPrimitive.content }
            assertTrue(words.any { it.startsWith("{P") }, "$text: a person placeholder stands in for the name: $words")
            assertTrue(ok(result).segments.isNotEmpty())
        }
    }

    // ------------------------------------------------------------------ the request
    @Test fun theRouteBodyCarriesIdsAndSpansNeverValuesOrNames() = runTest {
        val sink = RecordingSink()
        val (_, http) = understand("lunch 300 from HDFC", calls(), sink)
        val sent = Json.parseToJsonElement(http.bodies.single()).jsonObject
        assertEquals("route", sent["purpose"]?.jsonPrimitive?.content)
        val body = sent["body"]!!.jsonObject
        assertEquals(listOf("lunch", "300", "from", "{ACCOUNT_1}"), body["words"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("""[{"id":"a1","words":[1,1]}]""", body["amounts"].toString())
        assertEquals("""[{"id":"ACCOUNT_1","default":true}]""", body["accounts"].toString())
        assertEquals("""[{"id":"e1","category":"c-food","date":"2026-11-22"}]""", body["recent"].toString(), "no amount, no note")
        assertTrue(body.keys.containsAll(listOf("settings", "screens", "help", "periods", "turns", "pending_ask", "language", "question")))
        // The trace shows exactly what was sent.
        assertEquals(
            sink.sent.single(),
            Json.parseToJsonElement(http.bodies.single()).jsonObject.let {
                """{"body":${it["body"]},"context":${it["context"]}}"""
            },
        )
        assertTrue(KeptItem.ACCOUNT_NAMES in sink.kept.single() && KeptItem.BALANCES in sink.kept.single())
    }

    @Test fun fc139_salaryAccountsNamesAndContactsNeverLeaveInAnyLanguage() = runTest {
        val messages = mapOf(
            Language.EN to "salary 73133 came, lunch 300 on HDFC, tell Canaryname at me@example.com",
            Language.HINGLISH to "salary 73133 aaya, HDFC se lunch 300, Canaryname ko 9876543210 pe batao",
            Language.HI to "सैलरी 73133 आई, HDFC से लंच 300, Canaryname को बताओ",
        )
        for ((language, text) in messages) {
            val (_, http) = understand(text, calls(), language = language)
            val sent = http.bodies.single()
            for (secret in listOf("73133", "73,133", "HDFC", "Canaryname", "me@example.com", "9876543210", "aaaaaaaa", "dinner with")) {
                assertFalse(secret in sent, "$language: '$secret' left the phone")
            }
            assertTrue("300" in sent, "$language: an expense the user typed may go")
        }
    }

    @Test fun anythingTheCanaryCheckFindsIsNotSentAtAll() = runTest {
        val sink = RecordingSink()
        val http = Scripted()
        val examples = listOf(WorkflowCard("by_account", listOf("how much from HDFC this month")))
        val r = CloudUnderstander(
            kit.converse(http),
            kit.call(sink),
            kit.clock,
            AppVersion("1"),
        ).understand(input("how much from my bank", workflows = examples))
        assertEquals(PennyError.NotAllowed("privacy_blocked"), assertIs<PennyResult.Err>(r).error)
        assertTrue(http.bodies.isEmpty(), "nothing sent")
        assertEquals(listOf(listOf("ACCOUNT_1")), sink.blocked)
        assertEquals(listOf<Stop>(Stop.PrivacyBlocked), sink.stops)
        assertTrue(sink.sent.isEmpty())
    }

    @Test fun aServerStopReachesTheSinkAndThePort() = runTest {
        val sink = RecordingSink()
        val (r, _) = understand("lunch 300", "", sink, http = Scripted(kit.err(503, "ServiceBusy")))
        assertEquals(PennyError.Unavailable(retryable = true), assertIs<PennyResult.Err>(r).error)
        assertEquals(listOf<Stop>(Stop.Busy), sink.stops)
    }

    // ------------------------------------------------------------------ the reply
    @Test fun logCallsBecomeSegmentsWithAccountPlaceholdersMappedBack() = runTest {
        val reply = calls(
            "log_entry" to """{"words":[0,1],"direction":"expense","amount":"a1","category":"c-food","account":"ACCOUNT_1"}""",
            "log_entry" to
                """{"words":[2,6],"direction":"expense","amount":"not_paid","category":"new","new_category_words":[2,2],"ask":{"template":"ASK_PAID_AMOUNT","slot_words":[2,2]}}""",
        )
        val u = ok(understand("lunch 300 auto wale 250 maange", reply).first)
        assertEquals(RouteReplyParser.MODEL_ID, u.modelId)
        val first = u.segments[0].fields as SegmentFields.Log
        assertEquals(AmountChoice.Candidate("a1"), first.amount)
        assertEquals(AccountChoice.Existing("acc-hdfc"), first.account)
        val second = u.segments[1]
        assertEquals(AmountChoice.NotPaid, (second.fields as SegmentFields.Log).amount)
        assertEquals(CategoryChoice.New(2..2), (second.fields as SegmentFields.Log).category)
        assertEquals(AskTemplate.ASK_PAID_AMOUNT, second.ask?.template)
    }

    @Test fun aCallThatDoesNotParseIsUnclearForItsWordsNeverGuessed() = runTest {
        val reply = calls(
            "log_entry" to """{"words":[0,1],"direction":"sideways","amount":"a1"}""",
            "teleport" to """{"words":[2,3]}""",
            "log_entry" to """not json""",
            "answer_question" to """{"words":[4,5],"workflow":"none_fits","why":"no workflow covers weekends"}""",
            "reply_short" to """{"words":[6,6],"kind":"out_of_scope","scope":"advice"}""",
        )
        val u = ok(understand("lunch 300 coffee 40 which weekend fund", reply).first)
        assertEquals(listOf(Intent.UNCLEAR, Intent.UNCLEAR, Intent.QUESTION, Intent.OUT_OF_SCOPE), u.segments.map { it.intent })
        assertEquals(listOf(0..1, 2..3, 4..5, 6..6), u.segments.map { it.words }, "the spanless broken call is dropped")
        val q = u.segments[2].fields as SegmentFields.Question
        assertNull(q.workflowId)
        assertEquals("no workflow covers weekends", q.reasoning)
        assertEquals(OutOfScopeKind.ADVICE, (u.segments[3].fields as SegmentFields.OutOfScope).kind)
    }

    @Test fun aReplyThatIsNotTheCallsShapeIsOneUnclearPart() = runTest {
        val u = ok(understand("lunch 300", "Sure! Here you go").first)
        assertEquals(listOf(Intent.UNCLEAR), u.segments.map { it.intent })
        assertEquals(0..1, u.segments.single().words)
        val lone = ok(understand("lunch 300", calls("log_entry" to "{oops")).first)
        assertEquals(listOf(0..1), lone.segments.map { it.words })
    }

    /** Review fix: a reply with no `calls` array crashed the parser with a NullPointerException; model output may never throw. */
    @Test fun noKindOfBrokenReplyEverThrowsAndEachIsOneUnclearPart() = runTest {
        val broken = listOf(
            "{}",
            """{"foo":1}""",
            """{"calls":null}""",
            """{"calls":"x"}""",
            """{"calls":{"a":1}}""",
            "[]",
            "",
            "null",
            """{"calls":[1]}""",
            """{"calls":[null]}""",
        )
        for (reply in broken) {
            val u = ok(understand("lunch 300", reply).first)
            assertEquals(listOf(Intent.UNCLEAR), u.segments.map { it.intent }, "reply <$reply>")
            assertEquals(0..1, u.segments.single().words, "reply <$reply>")
        }
        // An empty list of calls is a valid answer that found nothing: no segments, the router says "I didn't get that".
        assertEquals(emptyList(), ok(understand("lunch 300", """{"calls":[]}""").first).segments)
    }
}
