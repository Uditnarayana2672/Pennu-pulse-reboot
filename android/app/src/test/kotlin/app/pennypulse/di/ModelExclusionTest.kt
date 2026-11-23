package app.pennypulse.di

import app.pennypulse.core.ailocal.ModelRuntime
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** P14 F1 (S8-C7): the voice model leaves memory before the understanding model loads, so the two are never resident together. */
class ModelExclusionTest {
    @Test fun theVoiceModelIsReleasedBeforeTheUnderstandingModelLoads() = runBlocking {
        val log = mutableListOf<String>()
        val runtime = ModelRuntime {
            log += "load"
            PennyResult.Err(PennyError.Unavailable(retryable = false))
        }.afterReleasing {
            log += "release voice"
        }
        runtime.load(File("model"))
        runtime.load(File("model"))
        assertEquals(listOf("release voice", "load", "release voice", "load"), log)
    }
}
