package app.pennypulse.formats

import app.pennypulse.domain.content.ContentType
import app.pennypulse.domain.gate.FeatureKeys
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.voice.VoiceFileRole
import app.pennypulse.domain.voice.VoiceModelManifest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** PP-D76 and S4-C6: what each source file under config/source is allowed to contain. */
class ConfigSourceFilesTest {
    private fun load(name: String): ConfigPayload {
        val bytes = File("../../../config/source/$name.json").readBytes()
        return assertIs<PennyResult.Ok<ConfigPayload>>(ConfigPayloadParser.parse(bytes), "$name.json must parse").value
    }

    /** The keys step 4 switches on (S4-C6): the mistake check, quotes and insights. */
    private val stepFour = setOf(FeatureKeys.MISTAKE_CHECK, FeatureKeys.QUOTES, FeatureKeys.INSIGHTS)

    @Test fun prodEnablesOnlyTheKeysWhoseCodeExistsToday() {
        val prod = load("prod")
        assertEquals("prod", prod.meta.channel)
        assertEquals(FeatureKeys.ALWAYS_ON + stepFour, prod.features.keys)
        assertTrue(prod.features.values.all { it == listOf("free") })
        assertTrue(prod.killSwitches.isEmpty())
    }

    @Test fun testMayEnableEveryKey() {
        val test = load("test")
        assertEquals("test", test.meta.channel)
        assertEquals(FeatureKeys.ALL.toSet(), test.features.keys)
    }

    @Test fun theVoiceManifestInTestParsesAndProdHasNone() {
        val parsed = assertIs<VoiceModelManifest.Parsed.Valid>(load("test").voiceManifest(), "models.voice in test.json must parse")
        val m = parsed.manifest
        assertEquals(VoiceFileRole.entries.toSet(), m.files.map { it.role }.toSet())
        assertTrue(m.baseUrl.startsWith("https://"))
        assertEquals(1, m.selfTest.size)
        assertEquals(null, load("prod").voiceManifest(), "no model is offered in prod until a manifest is published there")
    }

    @Test fun theTextManifestInTestParsesAndProdHasNone() {
        val m = assertNotNull(load("test").textManifest(), "models.text in test.json must parse")
        assertTrue(m.baseUrl.startsWith("https://"))
        assertEquals(m.baseUrl.substringAfterLast("/text/"), m.version, "the folder on the host is the version")
        assertEquals(null, load("prod").textManifest(), "no text model is offered in prod until a manifest is published there")
    }

    @Test fun exampleIsNeverOnTheProdChannelAndCarriesPlaceholders() {
        val example = load("example")
        assertEquals("test", example.meta.channel)
        assertTrue(example.campaigns != null && example.content != null)
    }

    @Test fun everyConfigVersionIsAtLeastOne() {
        listOf("prod", "test", "example").forEach { assertTrue(load(it).meta.configVersion >= 1, it) }
    }

    @Test fun stepFourRaisedTheVersionOfBothPublishedFiles() {
        listOf("prod", "test").forEach { assertTrue(load(it).meta.configVersion >= 2, "$it must be newer than the version 1 already published and bundled") }
    }

    // The content section (S4-C5, C1): the same library in both source files and in the copy bundled in the app.

    private val bundled get() = File("../../app/src/main/assets/content/bundled.json").readText()

    @Test fun bothSourceFilesCarryTheSameValidLibraryAsTheBundledCopy() {
        val fallback = ContentParser.parseText(bundled)
        assertTrue(fallback.isNotEmpty())
        listOf("prod", "test").forEach { name ->
            assertEquals(fallback, ContentParser.parse(load(name).content), "$name.json content must equal app/src/main/assets/content/bundled.json")
        }
    }

    @Test fun everyBundledItemIsValidSoNothingWasSilentlyDropped() {
        // The parser skips a bad item without a word; count the raw items to be sure none was.
        val raw = Regex(""""id":""").findAll(bundled).count()
        assertEquals(raw, ContentParser.parseText(bundled).size)
    }

    /** C1: seeded with ONLY the Franklin quote and original lines written as "Penny Pulse" (no famous attributions). */
    @Test fun theSeedIsFranklinPlusOriginalPennyPulseLinesOnly() {
        val items = ContentParser.parseText(bundled)
        val franklin = items.single { it.id == "q-franklin-leak" }
        assertEquals("Beware of little expenses; a small leak will sink a great ship.", franklin.body)
        assertEquals("Benjamin Franklin, The Way to Wealth (1758)", franklin.source)
        assertEquals(listOf("small_leaks"), franklin.situations)
        assertEquals("cautionary", franklin.tone?.key)
        val others = items.filter { it.type == ContentType.QUOTE && it.id != "q-franklin-leak" }
        assertTrue(others.isNotEmpty() && others.all { it.source == "Penny Pulse" }, "every other quote is ours")
        assertTrue(items.filter { it.type != ContentType.TEMPLATE }.all { it.lang == "en" }, "Udit adds other languages and verified quotes later")
        // P13 part F: Penny's fixed lines (templates) ship in every wave 1 language from the start.
        assertEquals(setOf("en", "hinglish", "hi"), items.filter { it.type == ContentType.TEMPLATE }.map { it.lang }.toSet())
    }

    @Test fun theSeedCoversEverySituationTheRulesAskFor() {
        val items = ContentParser.parseText(bundled)
        val quoteSituations = items.filter { it.type == ContentType.QUOTE }.flatMap { it.situations }.toSet()
        assertEquals(setOf("essential", "budget_crossed", "big_purchase", "small_leaks", "income", "milestone"), quoteSituations)
        val wording = items.filter { it.type == ContentType.INSIGHT_TEXT }.flatMap { it.situations }.toSet()
        val expected = setOf("pace_over", "pace_on", "pace_under", "vs_last_month_less", "vs_last_month_more")
        assertEquals(expected + setOf("repetition", "streak", "first_expense", "first_income", "no_spend"), wording)
        // Essential lines are never cautionary (Quote Engine.md, situation 1).
        assertTrue(items.filter { "essential" in it.situations }.none { it.tone?.key == "cautionary" })
    }
}
