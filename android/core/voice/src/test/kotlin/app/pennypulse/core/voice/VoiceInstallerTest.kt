package app.pennypulse.core.voice

import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.voice.VoiceDeviceBar
import app.pennypulse.domain.voice.VoiceDeviceSupport
import app.pennypulse.domain.voice.VoiceFileRole
import app.pennypulse.domain.voice.VoiceInstallState
import app.pennypulse.domain.voice.VoiceModelFile
import app.pennypulse.domain.voice.VoiceModelManifest
import app.pennypulse.domain.voice.VoiceModelOffer
import app.pennypulse.domain.voice.VoiceSelfTestClip
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test

class VoiceInstallerTest {
    private val root = Files.createTempDirectory("voice").toFile()

    @After fun clean() {
        root.deleteRecursively()
    }

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private val contents = mapOf(
        "enc.onnx" to ByteArray(40) { 1 },
        "dec.onnx" to ByteArray(60) { 2 },
        "tokens.txt" to ByteArray(10) { 3 },
        "vad.onnx" to ByteArray(8) { 4 },
        "clip.wav" to ByteArray(12) { 5 },
    )

    private fun manifest(version: String = "1", appMin: Int = 1) = VoiceModelManifest(
        modelId = "whisper-tiny-int8",
        version = version,
        baseUrl = "https://models.example.test/$version",
        files = listOf(
            VoiceModelFile("enc.onnx", 40, sha(contents.getValue("enc.onnx")), VoiceFileRole.ENCODER),
            VoiceModelFile("dec.onnx", 60, sha(contents.getValue("dec.onnx")), VoiceFileRole.DECODER),
            VoiceModelFile("tokens.txt", 10, sha(contents.getValue("tokens.txt")), VoiceFileRole.TOKENS),
            VoiceModelFile("vad.onnx", 8, sha(contents.getValue("vad.onnx")), VoiceFileRole.VAD),
            VoiceModelFile("clip.wav", 12, sha(contents.getValue("clip.wav")), VoiceFileRole.CLIP),
        ),
        languages = listOf("en"),
        minAppVersion = appMin,
        deviceBar = VoiceDeviceBar(minSdk = 26, minRamMb = 1000, spaceFactor = 2),
        selfTest = listOf(VoiceSelfTestClip("clip.wav", "auto 250")),
    )

    private class MemoryStore : VoiceModelStore {
        var record = VoiceInstalled()
        override fun read() = record
        override fun write(model: VoiceInstalled) {
            record = model
        }
    }

    /** Writes the manifest's bytes, carrying on from what is already there. [corrupt] names files that arrive wrong. */
    private inner class FakeDelivery(var corrupt: Set<String> = emptySet(), var failOn: String? = null, var hang: String? = null) : ModelDelivery {
        val fetched = mutableListOf<String>()
        val hangStarted = CompletableDeferred<Unit>()

        override suspend fun fetch(manifest: VoiceModelManifest, file: VoiceModelFile, target: File, onBytes: (Long) -> Unit): PennyResult<Unit> {
            fetched += file.name
            val bytes = contents.getValue(file.name).copyOf().also { if (file.name in corrupt) it[0] = 99 }
            if (file.name == failOn) {
                target.writeBytes(bytes.copyOf(bytes.size / 2))
                return PennyResult.Err(PennyError.Unexpected("net"))
            }
            if (file.name == hang) {
                target.writeBytes(bytes.copyOf(bytes.size / 2))
                hangStarted.complete(Unit)
                CompletableDeferred<Unit>().await()
            }
            target.writeBytes(bytes)
            onBytes(bytes.size.toLong())
            return PennyResult.Ok(Unit)
        }
    }

    private class Setup(
        val installer: VoiceModelInstaller,
        val store: MemoryStore,
        val delivery: FakeDelivery,
        val gate: () -> GateDecision,
        val released: () -> Int,
    )

    private var decision: GateDecision = GateDecision.Allowed
    private var free = 10_000L
    private var report: PennyResult<VoiceSelfTestReport> = PennyResult.Ok(VoiceSelfTestReport(1, 1, 1, 0, 200, true))
    private var testedFiles: VoiceModelFiles? = null
    private var releases = 0

    private fun setup(delivery: FakeDelivery = FakeDelivery(), store: MemoryStore = MemoryStore(), appVersion: Int = 5): Setup {
        val installer = VoiceModelInstaller(
            root = root,
            store = store,
            delivery = delivery,
            tester = VoiceSelfTester { files, _ ->
                testedFiles = files
                report
            },
            deviceFacts = { VoiceDeviceFacts(setOf("arm64-v8a"), 34, 4_000_000_000L, free) },
            gate = { decision },
            appVersion = appVersion,
            releaseVoice = { releases++ },
            io = Dispatchers.Unconfined,
        )
        return Setup(installer, store, delivery, { decision }, { releases })
    }

    private fun versionFiles(v: String) = File(root, v).listFiles()?.map { it.name }?.sorted()

    // ---- the machine: every transition, nothing else ----

    @Test fun theMachineAllowsTheListedMovesAndNothingElse() {
        val s = VoiceInstallState.entries
        val allowed = mapOf(
            (VoiceInstallState.NOT_INSTALLED to VoiceInstallEvent.START) to VoiceInstallState.DOWNLOADING,
            (VoiceInstallState.READY to VoiceInstallEvent.START) to VoiceInstallState.DOWNLOADING,
            (VoiceInstallState.MARGINAL to VoiceInstallEvent.START) to VoiceInstallState.DOWNLOADING,
            (VoiceInstallState.FAILED to VoiceInstallEvent.START) to VoiceInstallState.DOWNLOADING,
            (VoiceInstallState.PAUSED to VoiceInstallEvent.START) to VoiceInstallState.DOWNLOADING,
            (VoiceInstallState.DOWNLOADING to VoiceInstallEvent.INTERRUPTED) to VoiceInstallState.PAUSED,
            (VoiceInstallState.VERIFYING to VoiceInstallEvent.INTERRUPTED) to VoiceInstallState.PAUSED,
            (VoiceInstallState.SELF_TEST to VoiceInstallEvent.INTERRUPTED) to VoiceInstallState.PAUSED,
            (VoiceInstallState.DOWNLOADING to VoiceInstallEvent.DOWNLOADED) to VoiceInstallState.VERIFYING,
            (VoiceInstallState.VERIFYING to VoiceInstallEvent.VERIFIED) to VoiceInstallState.SELF_TEST,
            (VoiceInstallState.SELF_TEST to VoiceInstallEvent.PASSED) to VoiceInstallState.READY,
            (VoiceInstallState.SELF_TEST to VoiceInstallEvent.SLOW_OR_WRONG) to VoiceInstallState.MARGINAL,
            (VoiceInstallState.DOWNLOADING to VoiceInstallEvent.FAILED) to VoiceInstallState.FAILED,
            (VoiceInstallState.VERIFYING to VoiceInstallEvent.FAILED) to VoiceInstallState.FAILED,
            (VoiceInstallState.SELF_TEST to VoiceInstallEvent.FAILED) to VoiceInstallState.FAILED,
            (VoiceInstallState.PAUSED to VoiceInstallEvent.FAILED) to VoiceInstallState.FAILED,
            (VoiceInstallState.DOWNLOADING to VoiceInstallEvent.CANCELLED) to VoiceInstallState.NOT_INSTALLED,
            (VoiceInstallState.VERIFYING to VoiceInstallEvent.CANCELLED) to VoiceInstallState.NOT_INSTALLED,
            (VoiceInstallState.SELF_TEST to VoiceInstallEvent.CANCELLED) to VoiceInstallState.NOT_INSTALLED,
            (VoiceInstallState.PAUSED to VoiceInstallEvent.CANCELLED) to VoiceInstallState.NOT_INSTALLED,
            (VoiceInstallState.FAILED to VoiceInstallEvent.CANCELLED) to VoiceInstallState.NOT_INSTALLED,
            (VoiceInstallState.NOT_INSTALLED to VoiceInstallEvent.REMOVED) to VoiceInstallState.NOT_INSTALLED,
            (VoiceInstallState.READY to VoiceInstallEvent.REMOVED) to VoiceInstallState.NOT_INSTALLED,
            (VoiceInstallState.MARGINAL to VoiceInstallEvent.REMOVED) to VoiceInstallState.NOT_INSTALLED,
            (VoiceInstallState.FAILED to VoiceInstallEvent.REMOVED) to VoiceInstallState.NOT_INSTALLED,
            (VoiceInstallState.PAUSED to VoiceInstallEvent.REMOVED) to VoiceInstallState.NOT_INSTALLED,
        )
        for (from in s) {
            for (event in VoiceInstallEvent.entries) {
                assertEquals(allowed[from to event], VoiceInstallMachine.next(from, event), "$from + $event")
            }
        }
    }

    // ---- install ----

    @Test fun aGoodInstallEndsReadyWithTheFilesInTheVersionFolder() = runTest {
        val t = setup()
        val result = t.installer.install(manifest())
        assertEquals(VoiceInstallState.READY, result.state)
        assertEquals("1", result.current?.version)
        assertEquals(listOf("clip.wav", "dec.onnx", "enc.onnx", "tokens.txt", "vad.onnx"), versionFiles("1"))
        assertFalse(File(root, ".staging-1").exists())
        assertEquals(result, t.store.record)
        assertEquals(1, releases, "the running voice model is released before the new one is tested")
        assertTrue(testedFiles?.encoder?.path?.contains(".staging-1") == true, "tested where it was downloaded, before it is moved into place")
    }

    @Test fun aBadHashKeepsTheOldModelAndDropsTheBadFile() = runTest {
        val t = setup()
        t.installer.install(manifest("1"))
        val bad = FakeDelivery(corrupt = setOf("dec.onnx"))
        val t2 = setup(bad, t.store)
        val result = t2.installer.install(manifest("2"))
        assertEquals(VoiceInstallState.READY, result.state)
        assertEquals("1", result.current?.version)
        assertEquals(VoiceInstallReason.HASH_MISMATCH, result.reason)
        assertNotNull(versionFiles("1"), "the working model is untouched")
        assertNull(versionFiles("2"))
        assertNotNull(VoiceModelLocator(root, t.store) { GateDecision.Allowed }.files())
    }

    @Test fun aBadHashWithNoOldModelIsFailedNotUsable() = runTest {
        val t = setup(FakeDelivery(corrupt = setOf("enc.onnx")))
        val result = t.installer.install(manifest())
        assertEquals(VoiceInstallState.FAILED, result.state)
        assertNull(result.current)
        assertNull(VoiceModelLocator(root, t.store) { GateDecision.Allowed }.files())
    }

    @Test fun anInterruptedInstallSettlesAsPausedAndCarriesOnWithoutRefetchingFinishedFiles() = runTest {
        val store = MemoryStore().apply { record = VoiceInstalled(VoiceInstallState.DOWNLOADING, null, "1") }
        File(root, ".staging-1").mkdirs()
        File(root, ".staging-1/enc.onnx").writeBytes(contents.getValue("enc.onnx"))
        val t = setup(store = store)
        assertEquals(VoiceInstallState.PAUSED, t.installer.status().state, "closed mid-download reads as paused")
        t.installer.install(manifest())
        assertEquals(listOf("dec.onnx", "tokens.txt", "vad.onnx", "clip.wav"), t.delivery.fetched, "the finished file is not fetched again")
        assertEquals(VoiceInstallState.READY, t.store.record.state)
    }

    @Test fun cancellingMidDownloadPausesAndKeepsTheParts() = runTest {
        val delivery = FakeDelivery(hang = "dec.onnx")
        val t = setup(delivery)
        val job = launch { t.installer.install(manifest()) }
        delivery.hangStarted.await()
        assertEquals(VoiceInstallState.DOWNLOADING, t.store.record.state)
        job.cancelAndJoin()
        assertEquals(VoiceInstallState.PAUSED, t.store.record.state)
        assertTrue(File(root, ".staging-1/dec.onnx").exists(), "the part stays so the next try carries on")
        t.installer.discardPending()
        assertFalse(File(root, ".staging-1").exists())
        assertEquals(VoiceInstallState.NOT_INSTALLED, t.store.record.state)
    }

    @Test fun aNetworkFailureKeepsThePartsAndTheNextTryResumes() = runTest {
        val delivery = FakeDelivery(failOn = "dec.onnx")
        val t = setup(delivery)
        val failed = t.installer.install(manifest())
        assertEquals(VoiceInstallState.FAILED, failed.state)
        assertEquals(VoiceInstallReason.NETWORK, failed.reason)
        delivery.failOn = null
        assertEquals(VoiceInstallState.READY, t.installer.install(manifest()).state)
        assertEquals(1, delivery.fetched.count { it == "enc.onnx" }, "the finished file was kept")
    }

    @Test fun noSpaceRefusesBeforeAnyDownload() = runTest {
        free = 100 // needs 2 x 130
        val t = setup()
        val result = t.installer.install(manifest())
        assertEquals(VoiceInstallReason.NO_SPACE, result.reason)
        assertEquals(VoiceInstallState.NOT_INSTALLED, result.state)
        assertTrue(t.delivery.fetched.isEmpty())
        assertFalse(File(root, ".staging-1").exists())
    }

    @Test fun anOldAppOrAnUnfitPhoneRefusesBeforeAnyDownload() = runTest {
        val old = setup(appVersion = 1)
        assertEquals(VoiceInstallReason.APP_TOO_OLD, old.installer.install(manifest(appMin = 2)).reason)
        assertTrue(old.delivery.fetched.isEmpty())
        val phone = setup()
        val m = manifest().copy(deviceBar = VoiceDeviceBar(minSdk = 99, minRamMb = 1000))
        assertEquals(VoiceInstallReason.UNSUPPORTED_DEVICE, phone.installer.install(m).reason)
        assertTrue(phone.delivery.fetched.isEmpty())
    }

    @Test fun theGateDecidesBeforeAnyDownload() = runTest {
        val cases = mapOf(
            GateDecision.Locked to VoiceInstallReason.LOCKED,
            GateDecision.Hidden to VoiceInstallReason.HIDDEN,
            GateDecision.Unsupported to VoiceInstallReason.UNSUPPORTED_GATE,
            GateDecision.LimitReached(1, 1, LocalDate.of(2026, 12, 1)) to VoiceInstallReason.UNSUPPORTED_GATE,
        )
        for ((gate, reason) in cases) {
            decision = gate
            val t = setup()
            val result = t.installer.install(manifest())
            assertEquals(reason, result.reason, "$gate")
            assertTrue(t.delivery.fetched.isEmpty(), "$gate")
        }
        decision = GateDecision.Allowed
        assertEquals(VoiceInstallState.READY, setup().installer.install(manifest()).state)
    }

    @Test fun aSlowOrWrongSelfTestKeepsTheModelAsMarginal() = runTest {
        report = PennyResult.Ok(VoiceSelfTestReport(1, 1, 0, 500, 1_800, false))
        val result = setup().installer.install(manifest())
        assertEquals(VoiceInstallState.MARGINAL, result.state)
        assertTrue(result.current?.marginal == true)
    }

    @Test fun aModelThatWillNotLoadIsFailedAndItsFilesAreDeleted() = runTest {
        report = PennyResult.Err(PennyError.Unexpected(VoiceInstallReason.LOAD_FAILED))
        val t = setup()
        val result = t.installer.install(manifest())
        assertEquals(VoiceInstallState.FAILED, result.state)
        assertEquals(VoiceInstallReason.LOAD_FAILED, result.reason)
        assertFalse(File(root, ".staging-1").exists())
        assertNull(versionFiles("1"))
    }

    @Test fun aNewVersionInstallsBesideTheOldOneThatKeepsWorkingUntilItPasses() = runTest {
        val t = setup()
        t.installer.install(manifest("1"))
        val delivery = FakeDelivery(hang = "dec.onnx")
        val t2 = setup(delivery, t.store)
        val job = launch { t2.installer.install(manifest("2")) }
        delivery.hangStarted.await()
        assertEquals(VoiceInstallState.UPDATING, t2.store.record.chooserState)
        assertNotNull(VoiceModelLocator(root, t.store) { GateDecision.Allowed }.files(), "the old model still loads")
        job.cancelAndJoin()
        assertEquals(VoiceInstallState.UPDATING, t2.store.record.chooserState, "paused, still the old model in use")
        val done = setup(store = t.store).installer.install(manifest("2"))
        assertEquals("2", done.current?.version)
        assertNull(versionFiles("1"), "the old version goes only after the new one passed")
    }

    @Test fun installingTheVersionAlreadyThereDoesNothing() = runTest {
        val t = setup()
        t.installer.install(manifest())
        val again = setup(store = t.store)
        assertEquals(VoiceInstallState.READY, again.installer.install(manifest()).state)
        assertTrue(again.delivery.fetched.isEmpty())
    }

    @Test fun deleteRemovesEveryFileAndUnloadsTheModel() = runTest {
        val t = setup()
        t.installer.install(manifest())
        val before = releases
        val result = t.installer.remove()
        assertEquals(VoiceInstalled(), result)
        assertEquals(before + 1, releases)
        assertTrue(root.listFiles { f -> f.isDirectory }.isNullOrEmpty())
        assertNull(VoiceModelLocator(root, t.store) { GateDecision.Allowed }.files())
    }

    // ---- gate on every load (C4) ----

    @Test fun theGateIsAskedOnEveryLoadSoAConfigChangeNeedsNoRestartOrDelete() = runTest {
        val t = setup()
        t.installer.install(manifest())
        val locator = VoiceModelLocator(root, t.store) { decision }
        assertNotNull(locator.files())
        decision = GateDecision.Locked // voice_local moved to pack-only
        assertNull(locator.files())
        assertTrue(File(root, "1/enc.onnx").exists(), "the file stays")
        decision = GateDecision.Allowed
        assertNotNull(locator.files())
        assertEquals(VoiceInstallState.READY, locator.installState())
    }

    @Test fun aMissingFileMeansNoModel() = runTest {
        val t = setup()
        t.installer.install(manifest())
        File(root, "1/vad.onnx").delete()
        assertNull(VoiceModelLocator(root, t.store) { GateDecision.Allowed }.files())
    }

    // ---- the screen's offer (C4) ----

    @Test fun theOfferFollowsTheGateAndTheDeviceCheck() {
        val s = VoiceDeviceSupport.SUPPORTED
        assertEquals(VoiceModelOffer.DOWNLOAD, VoiceModelOffer.decide(GateDecision.Allowed, s))
        assertEquals(VoiceModelOffer.PURCHASE_PACK, VoiceModelOffer.decide(GateDecision.Locked, s))
        assertEquals(VoiceModelOffer.HIDDEN, VoiceModelOffer.decide(GateDecision.Hidden, s))
        assertEquals(VoiceModelOffer.UNSUPPORTED, VoiceModelOffer.decide(GateDecision.Unsupported, s))
        assertEquals(VoiceModelOffer.UNSUPPORTED, VoiceModelOffer.decide(GateDecision.Allowed, VoiceDeviceSupport.UNSUPPORTED))
        assertEquals(
            VoiceModelOffer.UNSUPPORTED,
            VoiceModelOffer.decide(GateDecision.Locked, VoiceDeviceSupport.UNSUPPORTED),
            "no point buying for a phone that cannot run it",
        )
        assertEquals(VoiceModelOffer.HIDDEN, VoiceModelOffer.decide(GateDecision.Hidden, VoiceDeviceSupport.UNSUPPORTED))
        assertEquals(VoiceModelOffer.NEEDS_SPACE, VoiceModelOffer.decide(GateDecision.Allowed, VoiceDeviceSupport.NEEDS_SPACE))
    }

    // ---- the record on disk ----

    @Test fun theRecordSurvivesAReadBack() {
        val file = File(root, "record.properties")
        val store = FileVoiceModelStore(file)
        assertEquals(VoiceInstalled(), store.read())
        val record = VoiceInstalled(
            VoiceInstallState.DOWNLOADING,
            InstalledVoice("1", "m", true, 130, "e", "d", "t", "v", VoiceSelfTestReport(2, 1, 1, 250, 400, false)),
            "2",
            "network",
        )
        store.write(record)
        assertEquals(record, store.read())
    }
}
