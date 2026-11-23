package app.pennypulse.core.ai.harness

import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.voice.EngineChoice
import app.pennypulse.domain.voice.ListenConfig
import app.pennypulse.domain.voice.SpeechAvailability
import app.pennypulse.domain.voice.SpeechEngine
import app.pennypulse.domain.voice.SpeechEvent
import app.pennypulse.domain.voice.SpeechInput
import app.pennypulse.domain.voice.SpeechRoute
import app.pennypulse.domain.voice.SpeechSession
import app.pennypulse.domain.voice.VoiceEntrySession
import app.pennypulse.domain.voice.VoiceIntakeResult
import java.io.File
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Test

/**
 * P14 F2: the J2 route-check messages, spoken. Each text is replayed as a recogniser's final result (the same events `FakeSpeechInput` in
 * `:core:voice` replays; `:core:ai` cannot see that Android module) through the speech session and the voice entry flow. What voice owns:
 * the words reach the harness exactly as heard (S8-C11, no cleaning), and the phone's own normalisers find every expected amount in them.
 * The understanding itself (intents, workflow) is the model's and is scored by the J2 script, not here.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GoldenTranscriptTest {
    private val dir = listOf(File("../../../tests/voice/golden"), File("tests/voice/golden")).first { it.exists() }

    private class Replay(private val text: String) : SpeechInput {
        override suspend fun availability(language: String?) = SpeechAvailability.READY

        override fun listen(config: ListenConfig): Flow<SpeechEvent> =
            flowOf(SpeechEvent.Ready, SpeechEvent.Final(text, SpeechEngine.WHISPER_LOCAL), SpeechEvent.Ended)

        override fun stop() = Unit
    }

    private fun run(file: String, language: Language) {
        val cases = Json.parseToJsonElement(File(dir, "$file.json").readText()).jsonObject["cases"]!!.jsonArray
        assertTrue(cases.size >= 25, "$file: the golden set is not empty")
        val problems = cases.mapNotNull { c ->
            val o: JsonObject = c.jsonObject
            val text = o["text"]!!.jsonPrimitive.content
            val want = (o["amountsMinor"] as JsonArray).map { it.jsonPrimitive.long }
            val scope = TestScope(UnconfinedTestDispatcher())
            val heard = mutableListOf<String>()
            val session = VoiceEntrySession(
                SpeechSession(Replay(text), SpeechRoute { EngineChoice.Use(SpeechEngine.WHISPER_LOCAL) }, scope),
                { text ->
                    heard += text
                    VoiceIntakeResult.NothingUnderstood()
                },
                scope,
            )
            session.start()
            val found = Preparer.prepare(PrepareRequest(text, language, LocalDate.of(2026, 11, 23))).amounts.map { it.value.minor }
            when {
                heard != listOf(text) -> "'$text': the harness got $heard"
                !found.containsAll(want) -> "'$text': want amounts $want, the normalisers found $found"
                else -> null
            }
        }
        if (problems.isNotEmpty()) fail("$file: ${problems.size} of ${cases.size} wrong\n" + problems.joinToString("\n"))
        assertEquals(emptyList(), problems)
    }

    @Test fun english() = run("en", Language.EN)

    @Test fun hinglish() = run("hinglish", Language.HINGLISH)

    @Test fun hindi() = run("hi", Language.HI)
}
