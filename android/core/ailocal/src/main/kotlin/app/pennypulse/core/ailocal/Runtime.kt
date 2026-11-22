package app.pennypulse.core.ailocal

import app.pennypulse.domain.ai.Confidence
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import java.io.File

/** One option of a decision question: an id the phone supplied, and a short label the model reads (a name, a word, a value). */
data class Option(val id: String, val label: String)

/**
 * One typed decision question (LLD 21 §5.3): [id] names it (`cut_before[3]`, `intent[0]`, `amount[1]`), [context] is the words it is
 * about, [options] are what the phone allows. The model only ever picks one of them.
 */
data class Question(val id: String, val context: String, val options: List<Option>)

/** The model's pick for one question: the option's index and how sure it is. */
data class Choice(val index: Int, val confidence: Confidence)

/** A model in memory. It answers one pass of questions about one message [state]; one answer per question, in order. */
interface LoadedModel {
    /** Model id and version, for the trace ("local model · rules-0.1"). */
    val id: String

    suspend fun answer(
        state: String,
        questions: List<Question>,
    ): List<Choice>

    fun close()
}

/**
 * Port: the model runtime (LLD 15 §5). It loads one model file. The first real runtime (LiteRT or ONNX Runtime, S7-C15) is a new
 * adapter behind this port and needs Udit's approval with its version; until then [RuntimeRegistry] knows only the rule model.
 */
fun interface ModelRuntime {
    suspend fun load(file: File): PennyResult<LoadedModel>
}

/** Picks the runtime that can read a file; a file none of them reads is refused, never guessed. */
class RuntimeRegistry(private val runtimes: List<Pair<(File) -> Boolean, ModelRuntime>>) : ModelRuntime {
    override suspend fun load(file: File): PennyResult<LoadedModel> =
        runtimes.firstOrNull { (reads, _) -> reads(file) }?.second?.load(file) ?: PennyResult.Err(PennyError.NotAllowed(NO_RUNTIME))

    companion object {
        /** No runtime in this build reads that file (a real model needs the approved runtime library first). */
        const val NO_RUNTIME = "runtime_not_included"
    }
}
