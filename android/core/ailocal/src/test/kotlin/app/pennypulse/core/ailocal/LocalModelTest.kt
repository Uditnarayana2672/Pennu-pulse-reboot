package app.pennypulse.core.ailocal

import app.pennypulse.core.ai.harness.CloudCall
import app.pennypulse.core.ai.harness.CloudSink
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.UnderstanderFactory
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.Identity
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.domain.ai.AmountChoice
import app.pennypulse.domain.ai.AskTemplate
import app.pennypulse.domain.ai.CategoryChoice
import app.pennypulse.domain.ai.CategoryOption
import app.pennypulse.domain.ai.Confidence
import app.pennypulse.domain.ai.Intent
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.ai.SegmentFields
import app.pennypulse.domain.ai.Understander
import app.pennypulse.domain.ai.Understanding
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.io.path.createTempDirectory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** P13 part I: the local-model path with the rule model and fakes; no real runtime exists yet (Phase 0 answer b). */
@OptIn(ExperimentalCoroutinesApi::class)
class LocalModelTest {
    private val today = LocalDate.parse("2026-11-22")
    private val clock: Clock = Clock.fixed(Instant.parse("2026-11-22T06:30:00Z"), ZoneOffset.UTC)
    private val food = CategoryOption("c-food", "Food", income = false)
    private val transport = CategoryOption("c-transport", "Transport", income = false)
    private val dir = createTempDirectory("models").toFile()

    private fun prepare(text: String) = Preparer.prepare(PrepareRequest(text, Language.HINGLISH, today, categories = listOf(food, transport)))

    private fun ruleFile(delayMs: Long = 0): File = File(dir, "rules-$delayMs.txt").apply {
        writeText("${RuleModelRuntime.HEADER}\nid rules-0.1\ndelay_ms $delayMs\n")
    }

    // ------------------------------------------------------------------ I2: the local Understander (Laya pass A/B skeleton)
    @Test fun twoEntriesBecomeTwoLogPartsWithTheirOwnAmountsAndCategories() = runTest {
        val input = prepare("auto 250 dinner 300")
        val u = LocalUnderstander(RuleModel("rules-0.1")).understand(input)
        assertEquals(listOf(0..1, 2..3), u.segments.map { it.words })
        assertEquals(listOf(Intent.LOG, Intent.LOG), u.segments.map { it.intent })
        val logs = u.segments.map { it.fields as SegmentFields.Log }
        assertEquals(input.amounts.map { AmountChoice.Candidate(it.id) }, logs.map { it.amount })
        assertEquals(listOf(CategoryChoice.Existing(transport.id), CategoryChoice.Existing(food.id)), logs.map { it.category })
        assertEquals("local model · rules-0.1", u.modelId, "the trace names it as the local model")
        assertTrue(u.confidence.keys.containsAll(listOf("intent[0]", "amount[0]", "intent[1]", "amount[1]")))
    }

    @Test fun anUnsureAmountIsLeftEmptyAndAsked() = runTest {
        val unsureAmount = object : LoadedModel {
            override val id = "unsure-amount"
            private val rules = RuleModel("r")

            override suspend fun answer(state: String, questions: List<Question>) =
                rules.answer(state, questions).mapIndexed { i, c -> if (questions[i].id.startsWith("amount")) c.copy(confidence = Confidence(400)) else c }

            override fun close() = Unit
        }
        val u = LocalUnderstander(unsureAmount).understand(prepare("auto 250"))
        val log = u.segments.single().fields as SegmentFields.Log
        assertEquals(AmountChoice.NoneSaid, log.amount, "money is never guessed (H10)")
        assertEquals(AskTemplate.ASK_WHICH_AMOUNT, u.segments.single().ask?.template)
    }

    @Test fun theModelOnlyEverSeesWordsAndPositionsNeverAmountValues() {
        val state = LocalUnderstander.state(prepare("chai 1,250"))
        assertFalse("125000" in state || "1250" in state.lines().filter { !it.startsWith("w ") }.joinToString())
        assertTrue(state.lines().any { it.startsWith("a a1 1 1") })
    }

    @Test fun anIntentBelowTheThresholdIsUnclear() = runTest {
        val unsure = object : LoadedModel {
            override val id = "unsure"

            override suspend fun answer(state: String, questions: List<Question>) = questions.map { Choice(0, Confidence(100)) }

            override fun close() = Unit
        }
        val u = LocalUnderstander(unsure).understand(prepare("auto 250"))
        assertEquals(listOf(Intent.UNCLEAR), u.segments.map { it.intent })
    }

    // ------------------------------------------------------------------ I4: the 20-sentence self-test and speed check
    @Test fun theRuleModelPassesTheSelfTestSoTheWholePathCanBeTriedOnAPhone() = runTest {
        val report = SelfTest(clock).run(RuleModel("rules-0.1"))
        assertEquals(20, report.total)
        assertEquals(20, report.amountsRight)
        assertTrue(report.passed)
    }

    @Test fun aModelThatGetsMoneyWrongDoesNotPass() = runTest {
        val wrong = object : LoadedModel {
            override val id = "wrong"
            private val rules = RuleModel("r")

            override suspend fun answer(state: String, questions: List<Question>) =
                rules.answer(state, questions).mapIndexed { i, c ->
                    if (questions[i].id.startsWith("amount")) Choice(questions[i].options.lastIndex, c.confidence) else c
                }

            override fun close() = Unit
        }
        val report = SelfTest(clock).run(wrong)
        assertEquals(0, report.amountsRight)
        assertFalse(report.passed)
    }

    // ------------------------------------------------------------------ I1: the model host (R10)
    private class CountingRuntime(private val model: LoadedModel = RuleModel("r")) : ModelRuntime {
        var loads = 0
        var closes = 0

        override suspend fun load(file: File): PennyResult<LoadedModel> {
            loads++
            return PennyResult.Ok(
                object : LoadedModel by model {
                    override fun close() {
                        closes++
                    }
                },
            )
        }
    }

    private fun TestScope.host(
        runtime: ModelRuntime,
        limitMs: Long = ModelHost.LIMIT_MS,
    ) = ModelHost(runtime, backgroundScope, StandardTestDispatcher(testScheduler), limitMs = limitMs)

    @Test fun theModelLoadsOnFirstUseStaysWarmAndUnloadsAfterTwoIdleMinutes() = runTest {
        val runtime = CountingRuntime()
        val host = host(runtime)
        val file = ruleFile()
        assertIs<PennyResult.Ok<Int>>(host.use(file) { 1 })
        assertIs<PennyResult.Ok<Int>>(host.use(file) { 2 })
        assertEquals(1, runtime.loads, "kept warm between uses")
        advanceTimeBy(ModelHost.IDLE_MS - 1)
        runCurrent()
        assertTrue(host.isLoaded)
        advanceTimeBy(2)
        runCurrent()
        assertFalse(host.isLoaded, "unloaded after two minutes idle")
        assertEquals(1, runtime.closes)
    }

    @Test fun fc183_lowMemoryOrTheBackgroundUnloadsAtOnceAndTheNextUseLoadsAgain() = runTest {
        val runtime = CountingRuntime()
        val host = host(runtime)
        val file = ruleFile()
        host.use(file) { }
        host.release()
        assertFalse(host.isLoaded)
        host.use(file) { }
        assertEquals(2, runtime.loads)
    }

    @Test fun overTwoSecondsIsATimeOutNotAnAnswer() = runTest {
        val slow = CountingRuntime(RuleModel("slow", delayMs = 2_500))
        val out = host(slow).use(ruleFile()) { m -> m.answer("", listOf(Question("intent[0:0-0]", "x", listOf(Option("log", "log"))))) }
        assertEquals(PennyResult.Err(PennyError.Unexpected(HostFailure.TIMED_OUT.code)), out)
    }

    @Test fun theLoadItselfIsNotTimed() = runTest {
        val slowLoad = object : ModelRuntime {
            override suspend fun load(file: File): PennyResult<LoadedModel> {
                delay(5_000)
                return PennyResult.Ok(RuleModel("r"))
            }
        }
        assertEquals(PennyResult.Ok(7), host(slowLoad).use(ruleFile()) { 7 })
    }

    @Test fun aCrashDropsTheModelAndNothingInstalledIsSaid() = runTest {
        val runtime = CountingRuntime()
        val host = host(runtime)
        val crash = host.use(ruleFile()) { error("runtime crashed") }
        assertEquals(PennyResult.Err(PennyError.Unexpected(HostFailure.CRASHED.code)), crash)
        assertFalse(host.isLoaded)
        assertEquals(PennyResult.Err(PennyError.Unexpected(HostFailure.NOT_INSTALLED.code)), host.use(null) { 1 })
    }

    @Test fun aFileNoRuntimeReadsIsRefused() = runTest {
        val registry = RuntimeRegistry(listOf(RuleModelRuntime::reads to RuleModelRuntime))
        val other = File(dir, "model.tflite").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        assertEquals(PennyResult.Err(PennyError.NotAllowed(RuntimeRegistry.NO_RUNTIME)), registry.load(other))
        assertIs<PennyResult.Ok<LoadedModel>>(registry.load(ruleFile()))
    }

    // ------------------------------------------------------------------ I3: can this phone run it?
    @Test fun theDeviceCheckFollowsLld15() {
        val good = DeviceFacts(arm64 = true, sdk = 34, totalRamBytes = 7_800_000_000L, freeStorageBytes = 4_000_000_000L)
        assertEquals(DeviceSupport.SUPPORTED, DeviceCheck.assess(good))
        assertEquals(DeviceSupport.UNSUPPORTED, DeviceCheck.assess(good.copy(arm64 = false)), "an x86 emulator")
        assertEquals(DeviceSupport.UNSUPPORTED, DeviceCheck.assess(good.copy(sdk = 30)), "older than Android 12")
        assertEquals(DeviceSupport.UNSUPPORTED, DeviceCheck.assess(good.copy(totalRamBytes = 3_900_000_000L)), "a 4 GB phone")
        assertEquals(DeviceSupport.SUPPORTED, DeviceCheck.assess(good.copy(totalRamBytes = 5_600_000_000L)), "a 6 GB phone reports a little less")
        assertEquals(DeviceSupport.NEEDS_SPACE, DeviceCheck.assess(good.copy(freeStorageBytes = 1_000_000_000L)))
    }

    // ------------------------------------------------------------------ install state machine
    @Test fun theInstallMachineAllowsOnlyItsOwnMoves() {
        var s = InstallState.NOT_INSTALLED
        for (e in listOf(InstallEvent.START, InstallEvent.SAVED, InstallEvent.LOADED, InstallEvent.PASSED)) s = InstallMachine.next(s, e)!!
        assertEquals(InstallState.READY, s)
        assertNull(InstallMachine.next(InstallState.NOT_INSTALLED, InstallEvent.PASSED), "no skipping the self-test")
        assertNull(InstallMachine.next(InstallState.COPYING, InstallEvent.LOADED))
        assertNull(InstallMachine.next(InstallState.SELF_TEST, InstallEvent.REMOVED), "only a settled model can be removed")
        assertNull(InstallMachine.next(InstallState.COPYING, InstallEvent.START), "one install at a time")
        assertEquals(InstallState.MARGINAL, InstallMachine.next(InstallState.SELF_TEST, InstallEvent.SLOW_OR_WRONG))
        assertEquals(InstallState.COPYING, InstallMachine.next(InstallState.READY, InstallEvent.START), "a new model can replace one in place")
        assertEquals(InstallState.NOT_INSTALLED, InstallMachine.next(InstallState.MARGINAL, InstallEvent.REMOVED))
    }

    private class MemoryStore : LocalModelStore {
        var model = InstalledModel()
        val states = mutableListOf<InstallState>()

        override suspend fun read() = model

        override suspend fun write(model: InstalledModel) {
            this.model = model
            states += model.state
        }
    }

    private inner class DirStorage : ModelStorage {
        override suspend fun stage(open: () -> InputStream): PennyResult<StoredFile> =
            try {
                val bytes = open().use { it.readBytes() }
                val f = File(dir, "staging").apply { writeBytes(bytes) }
                PennyResult.Ok(
                    StoredFile(
                        f.path,
                        bytes.size.toLong(),
                        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
                            "%02x".format(it)
                        },
                    ),
                )
            } catch (ignored: IOException) {
                PennyResult.Err(PennyError.Unexpected("copy_failed"))
            }

        override suspend fun promote(staged: StoredFile): StoredFile {
            val target = File(dir, "model-${staged.sha256.take(8)}")
            File(staged.path).renameTo(target)
            return staged.copy(path = target.path)
        }

        override suspend fun delete(path: String) {
            File(path).delete()
        }
    }

    private fun bytes(text: String): () -> InputStream = { ByteArrayInputStream(text.toByteArray()) }

    private fun TestScope.installer(store: MemoryStore) =
        LocalModelInstaller(store, DirStorage(), RuntimeRegistry(listOf(RuleModelRuntime::reads to RuleModelRuntime)), host(CountingRuntime()), SelfTest(clock))

    @Test fun aGoodFileGoesThroughEveryStateToReady() = runTest {
        val store = MemoryStore()
        val m = installer(store).install(bytes("${RuleModelRuntime.HEADER}\nid rules-0.1\n"))
        assertEquals(listOf(InstallState.COPYING, InstallState.LOADING, InstallState.SELF_TEST, InstallState.READY), store.states)
        assertEquals("rules-0.1", m.modelId)
        assertTrue(m.usable && File(m.path!!).exists())
        assertEquals(20, m.report?.amountsRight)
    }

    @Test fun aSlowModelIsKeptAsMarginal() = runTest {
        val store = MemoryStore()
        val clock = object : Clock() {
            var now = 0L

            override fun getZone() = ZoneOffset.UTC

            override fun withZone(zone: java.time.ZoneId?) = this

            override fun instant(): Instant = Instant.ofEpochMilli(now).also { now += 1_400 }
        }
        val m = LocalModelInstaller(
            store,
            DirStorage(),
            RuntimeRegistry(listOf(RuleModelRuntime::reads to RuleModelRuntime)),
            host(CountingRuntime()),
            SelfTest(clock),
        )
            .install(bytes("${RuleModelRuntime.HEADER}\nid slow\n"))
        assertEquals(InstallState.MARGINAL, m.state, "1.4 s a sentence is too slow, so the cloud is preferred")
        assertTrue(m.usable)
    }

    @Test fun aFileNoRuntimeReadsLeavesTheOldModelInPlace() = runTest {
        val store = MemoryStore()
        val installer = installer(store)
        val first = installer.install(bytes("${RuleModelRuntime.HEADER}\nid rules-0.1\n"))
        val again = installer.install(bytes("not a model"))
        assertEquals(first.path, again.path, "the lifetime promise: a bad new file never removes the working one")
        assertEquals(InstallState.READY, again.state)
        assertEquals(RuntimeRegistry.NO_RUNTIME, again.reason)
        assertTrue(File(first.path!!).exists())
    }

    @Test fun withNothingInstalledAFailedFileSaysWhy() = runTest {
        val store = MemoryStore()
        val m = installer(store).install(bytes("not a model"))
        assertEquals(InstallState.FAILED, m.state)
        assertEquals(RuntimeRegistry.NO_RUNTIME, m.reason)
        assertFalse(m.usable)
    }

    @Test fun anInstallInterruptedByTheAppClosingSettles() = runTest {
        assertEquals(InstallState.FAILED, InstalledModel(InstallState.COPYING).settled().state)
        val report = SelfTestReport(20, 20, 20, 3, 5)
        assertEquals(InstallState.READY, InstalledModel(InstallState.SELF_TEST, path = "/m", report = report).settled().state)
        val store = MemoryStore().apply { model = InstalledModel(InstallState.LOADING) }
        assertEquals(InstallState.READY, installer(store).install(bytes("${RuleModelRuntime.HEADER}\nid r\n")).state, "a new install still works")
    }

    @Test fun removingDeletesTheFileAndGoesBackToTheCloudPath() = runTest {
        val store = MemoryStore()
        val installer = installer(store)
        val m = installer.install(bytes("${RuleModelRuntime.HEADER}\nid rules-0.1\n"))
        assertEquals(InstallState.NOT_INSTALLED, installer.remove().state)
        assertFalse(File(m.path!!).exists())
    }

    // ------------------------------------------------------------------ I6: fallback per plan (only canUse decides)
    private class Sink : CloudSink {
        val stops = mutableListOf<Stop>()

        override suspend fun shaped(payload: String, maskedText: String, kept: Set<KeptItem>, startMs: Long, endMs: Long) = Unit

        override suspend fun blocked(leaks: List<String>, startMs: Long, endMs: Long) = Unit

        override suspend fun stopped(stop: Stop) {
            stops += stop
        }
    }

    private var cloudCalls = 0
    private val cloud = UnderstanderFactory {
        Understander {
            cloudCalls++
            PennyResult.Ok(Understanding(emptyList(), "cloud"))
        }
    }

    private fun gate(
        slm: GateDecision,
        cloud: GateDecision,
    ) = FeatureGate { key ->
        when (key) {
            FeatureKeys.SLM_LOGGING -> slm
            FeatureKeys.CLOUD_ALLOWANCE -> cloud
            else -> GateDecision.Allowed
        }
    }

    private suspend fun TestScope.understand(
        model: InstalledModel,
        gate: FeatureGate,
        runtime: ModelRuntime = CountingRuntime(),
        text: String = "auto 250",
    ): Pair<PennyResult<Understanding>, Sink> {
        val store = MemoryStore().apply { this.model = model }
        val path = LocalPath(store, host(runtime), gate)
        val sink = Sink()
        val out = LocalFirstUnderstanders(path, cloud).forQuestion(CloudCall("req", emptyList(), Identity(), emptyList(), sink)).understand(prepare(text))
        return out to sink
    }

    private val ready get() = InstalledModel(InstallState.READY, path = ruleFile().path, modelId = "rules-0.1")

    @Test fun aReadyModelTheGateAllowsAnswersOnThePhone() = runTest {
        val (out, _) = understand(ready, gate(GateDecision.Allowed, GateDecision.Allowed))
        assertTrue((out as PennyResult.Ok).value.modelId.startsWith("local model"))
        assertEquals(0, cloudCalls)
    }

    @Test fun withoutSlmLoggingInThePlanTheModelIsNotUsed() = runTest {
        understand(ready, gate(GateDecision.Locked, GateDecision.Allowed))
        assertEquals(1, cloudCalls, "the gate, not the file, decides (S7-C14)")
    }

    @Test fun aFailingLocalModelFallsBackToTheCloudWhenThePlanHasIt() = runTest {
        val broken = object : ModelRuntime {
            override suspend fun load(file: File): PennyResult<LoadedModel> = PennyResult.Err(PennyError.Unexpected("bad"))
        }
        val (out, sink) = understand(ready, gate(GateDecision.Allowed, GateDecision.Allowed), broken)
        assertEquals("cloud", (out as PennyResult.Ok).value.modelId)
        assertTrue(sink.stops.isEmpty())
    }

    @Test fun withoutACloudRouteAFailureSaysTryAgainOrUseThePlusPage() = runTest {
        val slow = CountingRuntime(RuleModel("slow", delayMs = 2_500))
        val (out, sink) = understand(ready, gate(GateDecision.Allowed, GateDecision.Locked), slow)
        assertIs<PennyResult.Err>(out)
        assertEquals(listOf<Stop>(Stop.LocalUnavailable), sink.stops)
        assertEquals(0, cloudCalls, "nothing was sent")
    }

    @Test fun whatTheSkeletonCannotReadGoesToTheCloudWhenAllowed() = runTest {
        understand(ready, gate(GateDecision.Allowed, GateDecision.Allowed), text = "turn on dark theme")
        assertEquals(1, cloudCalls)
    }

    @Test fun aMarginalModelIsSkippedEvenWithoutCloud() = runTest {
        val marginal = ready.copy(state = InstallState.MARGINAL)
        understand(marginal, gate(GateDecision.Allowed, GateDecision.Allowed))
        assertEquals(1, cloudCalls)
        val (out, _) = understand(marginal, gate(GateDecision.Allowed, GateDecision.LimitReached(10, 10, today)))
        assertIs<PennyResult.Err>(out)
        assertEquals(1, cloudCalls)
    }

    @Test fun theNoteBoxTakesASlowModelButNeverOneThatGetsMoneyWrong() = runTest {
        val slow = ready.copy(state = InstallState.MARGINAL, report = SelfTestReport(20, 20, 20, 2_500, 4_000))
        val store = MemoryStore().apply { model = slow }
        var slm: GateDecision = GateDecision.Allowed
        val path = LocalPath(store, host(CountingRuntime()), FeatureGate { if (it == FeatureKeys.SLM_LOGGING) slm else GateDecision.Allowed })
        assertTrue(path.readsNotes(), "slow is fine: the note box has no cloud to prefer")
        assertEquals(false, path.ready(), "the chat still prefers the cloud")
        store.model = slow.copy(report = SelfTestReport(20, 19, 20, 500, 900))
        assertEquals(false, path.readsNotes(), "a wrong amount rules it out")
        store.model = ready
        slm = GateDecision.Locked
        assertEquals(false, path.readsNotes(), "not in the plan")
    }

    @Test fun movingSlmLoggingInTheGateSwitchesThePathWithNoCodeChange() = runTest {
        val store = MemoryStore().apply { model = ready }
        var slm: GateDecision = GateDecision.Locked
        val path = LocalPath(store, host(CountingRuntime()), FeatureGate { if (it == FeatureKeys.SLM_LOGGING) slm else GateDecision.Allowed })
        assertEquals(LocalRoute.NONE, path.route())
        slm = GateDecision.Allowed
        assertEquals(LocalRoute.LOCAL, path.route())
        assertTrue(path.ready())
    }

    @Test fun al46UncertainLocalAnswerWithExhaustedAllowanceStaysOnPhone() = runTest {
        val (out, _) = understand(ready, gate(GateDecision.Allowed, GateDecision.LimitReached(10, 10, today)), text = "turn on dark theme")
        assertTrue(assertIs<PennyResult.Ok<Understanding>>(out).value.segments.any { it.intent == Intent.UNCLEAR })
        assertEquals(0, cloudCalls)
    }
}
