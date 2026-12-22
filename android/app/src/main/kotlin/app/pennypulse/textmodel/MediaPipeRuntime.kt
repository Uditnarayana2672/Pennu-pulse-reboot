package app.pennypulse.textmodel

import android.content.Context
import android.util.Log
import app.pennypulse.core.ailocal.LlmModel
import app.pennypulse.core.ailocal.LoadedModel
import app.pennypulse.core.ailocal.ModelRuntime
import app.pennypulse.core.ailocal.TextGenerator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import java.io.File

/**
 * The text model's runtime (Udit, 19 Dec 2026): Qwen2.5-0.5B-Instruct as a MediaPipe LLM Inference bundle, on the phone's CPU. It loads
 * any file the rule model does not claim; a file MediaPipe can't read fails the install and the phone keeps what it had.
 */
class MediaPipeRuntime(private val context: Context) : ModelRuntime {
    override suspend fun load(file: File): PennyResult<LoadedModel> =
        try {
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(file.path)
                .setMaxTokens(MAX_TOKENS)
                .build()
            PennyResult.Ok(LlmModel(MODEL_ID, MediaPipeGenerator(LlmInference.createFromOptions(context, options))))
        } catch (@Suppress("TooGenericExceptionCaught") e: RuntimeException) {
            failed(e, file)
        } catch (e: LinkageError) {
            // The native library is missing or doesn't match this phone.
            failed(e, file)
        }

    /** Why, for the phone's log: the library's own words, never the file's path, a prompt or a reply. */
    private fun failed(e: Throwable, file: File): PennyResult<LoadedModel> {
        Log.w(TAG, "load failed: ${e.javaClass.simpleName} ${e.message.orEmpty().replace(file.path, "<model>").take(MAX_REASON)}")
        return PennyResult.Err(PennyError.Unexpected(LOAD_FAILED))
    }

    private companion object {
        const val MODEL_ID = "qwen2.5-0.5b-instruct"

        /** Prompt and reply together: a line's questions fit in a few hundred tokens. */
        const val MAX_TOKENS = 1024
        const val LOAD_FAILED = "load_failed"
        const val TAG = "PennyTextModel"
        const val MAX_REASON = 400
    }
}

/** One prompt through Qwen's chat template; the model host already runs this on its own inference thread. */
private class MediaPipeGenerator(private val llm: LlmInference) : TextGenerator {
    /** Always the likeliest answer (the library's default samples at random), so the same line reads the same way every time. */
    private val options = LlmInferenceSession.LlmInferenceSessionOptions.builder().setTopK(1).setTemperature(0f).build()

    override suspend fun generate(prompt: String): String =
        LlmInferenceSession.createFromOptions(llm, options).use { session ->
            session.addQueryChunk("<|im_start|>system\n$SYSTEM<|im_end|>\n<|im_start|>user\n$prompt<|im_end|>\n<|im_start|>assistant\n")
            session.generateResponse()
        }

    override fun close() = llm.close()

    private companion object {
        const val SYSTEM = "You sort personal expenses into the categories you are given. Reply with a category name only."
    }
}
