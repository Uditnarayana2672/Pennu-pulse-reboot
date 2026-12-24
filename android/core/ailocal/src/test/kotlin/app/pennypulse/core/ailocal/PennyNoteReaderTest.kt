package app.pennypulse.core.ailocal

import app.pennypulse.core.ai.harness.CloudCall
import app.pennypulse.core.ai.harness.CloudReadiness
import app.pennypulse.core.ai.harness.ContextSnapshot
import app.pennypulse.core.ai.harness.Router
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.harness.UnderstandingValidator
import app.pennypulse.domain.ai.AccountOption
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Direction
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.LearnedHint
import app.pennypulse.domain.ai.PreparedInput
import app.pennypulse.domain.ai.Segment
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.budget.AddMode
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.localmodel.NoteCloudStop
import app.pennypulse.domain.localmodel.NoteEntry
import app.pennypulse.domain.localmodel.NoteGap
import app.pennypulse.domain.localmodel.NoteRead
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The note box end to end: the line a person types, and the entry it becomes (Udit, 22 Dec 2026). */
class PennyNoteReaderTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val categories = listOf(
        "Food", "Groceries", "Transport", "Rent & Housing", "Bills & Utilities", "Health", "Personal care", "Shopping", "Entertainment", "Education",
        "EMI & Loans", "Lunch + Snacks", "clothing", "Fruits and eggs", "Money view EMI", "unexpected expense",
        // Categories named after a bank, several with "EMI" in them, and "outside food" beside "Food".
        "HDFC Bank EMI", "accomodation", "outside food",
    ).map { CategoryOption(it, it, income = false) } + listOf("Salary", "Other income").map { CategoryOption(it, it, income = true) }
    private val accounts = listOf(AccountOption("hdfc", "hdfc", true), AccountOption("cash", "Cash", false), AccountOption("icici", "ICICI Bank", false))

    private var readiness = CloudReadiness.READY
    private var cloudPlan: GateDecision = GateDecision.Allowed
    private val sentToCloud = mutableListOf<String>()
    private var cloudAnswer: suspend (PreparedInput, CloudCall) -> PennyResult<Understanding> = { input, _ -> log(input, "unexpected expense") }

    private fun log(input: PreparedInput, category: String?): PennyResult<Understanding> = PennyResult.Ok(
        Understanding(
            listOf(
                Segment(
                    input.words.indices,
                    Intent.LOG,
                    SegmentFields.Log(
                        Direction.EXPENSE,
                        AmountChoice.Candidate(input.amounts.first().id),
                        category?.let { CategoryChoice.Existing(it) } ?: CategoryChoice.NoneFits,
                    ),
                ),
            ),
            "cloud",
        ),
    )

    private fun TestScope.reader(
        installed: InstalledModel = InstalledModel(),
        gen: TextGenerator? = null,
        history: Map<String, String> = emptyMap(),
    ): PennyNoteReader {
        val gate = FeatureGate { if (it == FeatureKeys.CLOUD_ALLOWANCE) cloudPlan else GateDecision.Allowed }
        val store = object : LocalModelStore {
            override suspend fun read() = installed

            override suspend fun write(model: InstalledModel) = Unit
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val runtime = ModelRuntime { _: File -> PennyResult.Ok(LlmModel("qwen", checkNotNull(gen))) }
        val host = ModelHost(runtime, CoroutineScope(backgroundScope.coroutineContext + dispatcher), dispatcher)
        val cloud = UnderstanderFactory { call ->
            Understander { input ->
                sentToCloud += input.text
                cloudAnswer(input, call)
            }
        }
        return PennyNoteReader(
            { ContextSnapshot(Language.EN, today, categories, accounts, cloud = readiness) },
            LocalPath(store, host, gate),
            cloud,
            UnderstandingValidator({ null }, gate),
            Router { "id" },
            { "request-1" },
            { words -> words.mapNotNull { w -> history[w.lowercase()]?.let { LearnedHint(w.lowercase(), it) } } },
        )
    }

    private suspend fun PennyNoteReader.ok(text: String): NoteRead = assertIs<PennyResult.Ok<NoteRead>>(read(text, null)).value

    private fun NoteEntry.shown() = "${note ?: "-"} | ${amount.minor / 100} | $categoryId | $accountId | ${today.toEpochDay() - date.toEpochDay()}d" +
        if (mode == AddMode.INCOME) " | in" else ""

    /** Everything here is read by the phone alone, with no model and no cloud. */
    @Test fun whatPeopleTypeBecomesTheEntryTheyMean() = runTest {
        val expected = mapOf(
            "Noodles 125 HDFc" to "Noodles | 125 | Food | hdfc | 0d",
            "noodles 125" to "noodles | 125 | Food | hdfc | 0d",
            "125 noodles hdfc" to "noodles | 125 | Food | hdfc | 0d",
            "spent 125 on noodles from HDFC bank" to "noodles | 125 | Food | hdfc | 0d",
            "Noodles for ₹125 using icici" to "Noodles | 125 | Food | icici | 0d",
            "paid 125 rs for noodles in cash" to "noodles | 125 | Food | cash | 0d",
            "got noodles 125" to "noodles | 125 | Food | hdfc | 0d",
            "auto 40 cash" to "auto | 40 | Transport | cash | 0d",
            "uber to office 230 yesterday" to "uber to office | 230 | Transport | hdfc | 1d",
            "eggs 12 pcs 84" to "eggs 12 pcs | 84 | Fruits and eggs | hdfc | 0d",
            "2 coffee 80" to "2 coffee | 80 | Food | hdfc | 0d",
            "samosa 2x15" to "samosa | 30 | Food | hdfc | 0d",
            "milk 2 packets 60" to "milk 2 packets | 60 | Groceries | hdfc | 0d",
            "snacks 50" to "snacks | 50 | Lunch + Snacks | hdfc | 0d",
            "electricity bill 1,250" to "electricity bill | 1250 | Bills & Utilities | hdfc | 0d",
            "shirt 799 15 dec" to "shirt | 799 | clothing | hdfc | 7d",
            "medicines 340" to "medicines | 340 | Health | hdfc | 0d",
            "rent 12000" to "rent | 12000 | Rent & Housing | hdfc | 0d",
            "petrol 1.5k icici" to "petrol | 1500 | Transport | icici | 0d",
            "food 120" to "food | 120 | Food | hdfc | 0d",
            "salary 50000 hdfc" to "salary | 50000 | Salary | hdfc | 0d | in",
            "hdfc emi 8500" to "emi | 8500 | HDFC Bank EMI | hdfc | 0d",
            "money view emi 5591 hdfc" to "money view emi | 5591 | Money view EMI | hdfc | 0d",
            "outside food 300 hdfc" to "outside food | 300 | outside food | hdfc | 0d",
            "chai pe 20 kharch kiye" to "chai | 20 | Food | hdfc | 0d",
        )
        val reader = reader()
        val wrong = expected.mapNotNull { (line, want) ->
            val read = reader.ok(line)
            val got = read.entries.joinToString(" ++ ") { it.shown() }.ifEmpty { "GAP ${read.leftover.map { it.gap }}" }
            if (got == want) null else "$line\n    want $want\n    got  $got"
        }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n", prefix = "\n"))
        assertTrue(sentToCloud.isEmpty(), "sent: $sentToCloud")
    }

    /** The account's name never picks the category by itself, even with a category named after the same bank. */
    @Test fun anAccountNameIsNotACategory() = runTest {
        readiness = CloudReadiness.NEEDS_SIGN_IN
        val line = "balloon decoration 45 hdfc"
        assertEquals(NoteGap.CATEGORY, reader().ok(line).leftover.single().gap)
        val known = reader(history = mapOf("hdfc" to "Transport", "balloon" to "Food"))
        assertEquals("balloon decoration | 45 | Food | hdfc | 0d", known.ok(line).entries.single().shown())
    }

    @Test fun oneLineCanHoldSeveralEntries() = runTest {
        val want = listOf("noodles | 125 | Food | hdfc | 0d", "auto | 40 | Transport | hdfc | 0d")
        val reader = reader()
        for (line in listOf("noodles 125, auto 40", "noodles 125 auto 40", "125 noodles 40 auto", "noodles 125\nauto 40", "noodles 125 & auto 40")) {
            assertEquals(want, reader.ok(line).entries.map { it.shown() }, line)
        }
        assertEquals("rice dal | 200 | Groceries | hdfc | 0d", reader.ok("rice, dal 200").entries.single().shown())
    }

    @Test fun aWordTheirOwnHistoryKnowsWinsOverTheRules() = runTest {
        val r = reader(history = mapOf("noodles" to "Lunch + Snacks", "zorbing" to "Entertainment"))
        assertEquals("Lunch + Snacks", r.ok("noodles 125").entries.single().categoryId)
        assertEquals("Entertainment", r.ok("zorbing 900").entries.single().categoryId)
    }

    @Test fun whatThePhoneCannotPlaceGoesToTheCloudWithoutAnyModelInstalled() = runTest {
        val read = reader().ok("noodles 125\nzorbing 900 icici")
        assertEquals(listOf("zorbing 900 icici"), sentToCloud)
        assertEquals("zorbing | 900 | unexpected expense | icici | 0d", read.entries.last().shown())
        assertEquals(NoteCloudStop.NONE, read.cloud)
    }

    @Test fun withoutTheCloudTheKnownLinesAreLoggedAndTheOthersStayWithTheReason() = runTest {
        readiness = CloudReadiness.NEEDS_SIGN_IN
        val signedOut = reader().ok("noodles 125\nzorbing 900")
        assertEquals(1, signedOut.entries.size)
        assertEquals(NoteGap.CATEGORY, signedOut.leftover.single().gap)
        assertEquals(NoteCloudStop.SIGN_IN, signedOut.cloud)
        readiness = CloudReadiness.NEEDS_NOTICE
        assertEquals(NoteCloudStop.NOTICE, reader().ok("zorbing 900").cloud)
        assertTrue(sentToCloud.isEmpty())
        readiness = CloudReadiness.READY
        cloudAnswer = { _, call ->
            call.sink.stopped(Stop.Offline)
            PennyResult.Err(PennyError.Unavailable(retryable = true))
        }
        assertEquals(NoteCloudStop.OFFLINE, reader().ok("zorbing 900").cloud)
        cloudPlan = GateDecision.Locked
        assertEquals(NoteCloudStop.LIMIT, reader().ok("zorbing 900").cloud)
    }

    @Test fun aLineWithNoAmountOrBetweenAccountsIsNeverGuessedOrSent() = runTest {
        val r = reader()
        assertEquals(NoteGap.AMOUNT, r.ok("noodles with friends").leftover.single().gap)
        assertEquals(NoteGap.TRANSFER, r.ok("500 hdfc to cash").leftover.single().gap)
        assertEquals(NoteGap.TRANSFER, r.ok("moved 500 to cash").leftover.single().gap)
        assertEquals(NoteGap.TRANSFER, r.ok("withdrew 2000").leftover.single().gap)
        assertTrue(sentToCloud.isEmpty())
    }

    @Test fun theOnPhoneModelOnlyStepsInWithoutTheCloudAndItsCategoryIsAGuess() = runTest {
        val gen = object : TextGenerator {
            override suspend fun generate(prompt: String) = "Entertainment"

            override fun close() = Unit
        }
        val installed = InstalledModel(InstallState.READY, modelId = "qwen", path = "/tmp/qwen.task")
        val r = reader(installed, gen)
        assertEquals("unexpected expense", r.ok("zorbing 900").entries.single().categoryId)
        readiness = CloudReadiness.NEEDS_SIGN_IN
        val e = reader(installed, gen).ok("zorbing 900").entries.single()
        assertEquals("Entertainment", e.categoryId)
        assertTrue(e.guessed)
        assertTrue(!r.ok("noodles 125").entries.single().guessed)
        assertEquals(1, sentToCloud.size)
    }

    @Test fun aCloudAnswerNeverChangesTheAmountOrTheAccountTheLineNames() = runTest {
        cloudAnswer = { input, _ -> log(input, null) }
        assertEquals(NoteGap.CATEGORY, reader().ok("zorbing 900").leftover.single().gap)
        cloudAnswer = { input, _ -> log(input, "Salary") }
        assertEquals(NoteGap.CATEGORY, reader().ok("zorbing 900").leftover.single().gap, "an income category never lands on an expense")
    }

    @Test fun anEntryWithNothingButACategoryKeepsNoEmptyNote() = runTest {
        assertNull(reader(history = emptyMap()).ok("125 hdfc").entries.firstOrNull()?.note)
    }
}
