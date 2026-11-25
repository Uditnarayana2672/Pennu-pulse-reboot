package app.pennypulse.core.ai.workflow

import app.pennypulse.core.actions.ActionCatalog
import app.pennypulse.core.actions.ActionContext
import app.pennypulse.core.actions.ActionExecutor
import app.pennypulse.core.actions.ActionName
import app.pennypulse.core.ai.context.MoneySnapshot
import app.pennypulse.core.ai.harness.Chip
import app.pennypulse.core.ai.harness.ChipAction
import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.QuestionAnswerer
import app.pennypulse.core.ai.harness.QuestionTask
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.TemplateKind
import app.pennypulse.core.ai.harness.Texts
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.privacy.ResultField
import app.pennypulse.domain.ai.SlotValue
import app.pennypulse.domain.chat.DataRow
import app.pennypulse.domain.gate.Channel
import app.pennypulse.domain.gate.FeatureGate
import app.pennypulse.domain.gate.GateDecision
import app.pennypulse.domain.port.PeriodNavigator
import app.pennypulse.domain.result.PennyError
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.result.getOrNull
import app.pennypulse.formats.SlotType
import app.pennypulse.formats.WorkflowFile

/** A workflow's cloud explanation request: the question, the instruction from the file and the step results with their sensitivity. */
data class ExplainCall(val task: QuestionTask, val workflowId: String, val instruction: String, val results: List<ResultField>)

/** What came back: the explanation to show, or why there is none (the numbers are then shown with a one-line note, R3). */
sealed interface Explained {
    data class Text(val text: String) : Explained

    data class NotShown(val reason: String, val stop: Stop? = null) : Explained
}

/** Port: the cloud explanation of an E workflow (LLD 21 §11, purpose `workflow_explain`), implemented in :core:aicloud. */
fun interface Explainer {
    suspend fun explain(
        call: ExplainCall,
        trace: RunTrace,
    ): Explained

    companion object {
        val NONE = Explainer { _, _ -> Explained.NotShown("no_cloud") }
    }
}

/**
 * Workflow runner v1 (LLD 21 §10.3, H12, P13 part F): the question's slots fill the file's `$slot` arguments; each step runs on the
 * phone through the [ActionExecutor] with channel AGENT, one trace step per action; then the answer is the content-library template
 * (H6, nothing leaves the phone) or, for an explanation workflow, one cloud call with the same request id (PP-D48) whose numbers are
 * guarded. A period with no entries answers "No entries for that period" with no cloud (FC-177); a missing explanation shows the
 * numbers and a one-line note (R3). Slots the question left out keep the previous answer's value when it is the same workflow
 * (LLD 21 §8.11), else the file's default.
 */
class WorkflowRunner(
    private val library: WorkflowLibrary,
    private val executor: ActionExecutor,
    private val catalog: ActionCatalog,
    private val periods: PeriodNavigator,
    private val gate: FeatureGate,
    private val texts: Texts,
    private val explainer: Explainer = Explainer.NONE,
    private val snapshot: MoneySnapshot? = null,
) : QuestionAnswerer {
    override suspend fun answer(
        task: QuestionTask,
        trace: RunTrace,
    ): Map<String, String> {
        val lang = task.input.language
        val file = task.question.workflowId?.let(library::runnable)
        if (file == null) {
            trace.emit(HarnessEvent.Replied(texts.template(lang, TemplateKind.CANT_ANSWER_YET), texts.suggestions(lang).map { Chip(it, ChipAction.Say(it)) }))
            return emptyMap()
        }
        if (!canRun(file, task)) {
            trace.emit(HarnessEvent.Stopped(Stop.Locked(file.featureKey)))
            return emptyMap()
        }
        val slots = slots(file, task)
        val categoryNames = task.input.categories.associate { it.id to it.name }
        val localSnapshot = snapshotFor(file, task)
        val outputs = mutableListOf<StepOutput>()
        for ((i, step) in file.steps.withIndex()) {
            val binding = WorkflowBindings.of(step.action) ?: return slots
            val args = StepArgs(
                step.args.mapValues { (_, v) -> if (v.startsWith("$")) slots[v.drop(1)].orEmpty() else v },
                periods,
                categoryNames,
                localSnapshot?.period?.id,
            )
            val call = binding.call(args)
            val cached = localSnapshot?.read(ActionName(step.action), call?.input)
            val running = trace.begin(StepName.RUN, Where.PHONE, if (cached != null) "Money snapshot" else "${step.action}($args)")
            if (call == null) {
                running.finish("no such period")
                outputs += StepOutput(emptyMap(), emptyList(), emptyMap(), null, EmptyReason.NO_DATA, "")
                continue
            }
            val spec = catalog.find(ActionName(step.action))?.spec ?: return slots
            val result = if (cached != null) PennyResult.Ok(cached) else executor.execute(spec.name, call.input, ActionContext(Channel.AGENT, locked = false))
            when (val r = result) {
                is PennyResult.Ok -> {
                    val out = OutputBuilder(spec, i + 1).also { binding.output(r.value, call.extra, it) }.build()
                    outputs += out
                    // What the step read, as the answer will show it: the plain keys (the `s<n>.` copies say the same thing).
                    trace.emit(HarnessEvent.StepData(out.values.filterKeys { !STEP_KEY.matches(it) }.map { (k, v) -> DataRow(k, v) }))
                    running.finish(out.summary)
                }
                is PennyResult.Err -> {
                    if (r.error != PennyError.NotFound) {
                        running.fail(r.error.messageKey)
                        trace.emit(HarnessEvent.Replied(texts.template(lang, TemplateKind.STEP_FAILED)))
                        return slots
                    }
                    running.finish("nothing found")
                    outputs += StepOutput(emptyMap(), emptyList(), emptyMap(), null, binding.notFound, "")
                }
            }
        }
        if (outputs.all { it.empty != null }) {
            val kind = if (outputs.any { it.empty == EmptyReason.NO_BUDGET }) TemplateKind.NO_BUDGET else TemplateKind.NO_DATA
            trace.emit(HarnessEvent.Replied(texts.template(lang, kind)))
            return slots
        }
        val values = outputs.fold(emptyMap<String, String>()) { acc, o -> acc + o.values }
        val visuals = listOfNotNull(file.visual?.let { v -> Visuals.build(v, outputs, texts.line(v.title, lang) ?: v.title) })
        val line = file.explain.template?.let { key ->
            (outputs.mapNotNull { it.variant }.map { "$key.$it" } + key).firstNotNullOfOrNull { texts.line(it, lang, values) }
        }
        val instruction = file.explain.instruction
        if (instruction == null) {
            trace.emit(HarnessEvent.Replied(line ?: texts.template(lang, TemplateKind.EXPLAIN_UNAVAILABLE), visuals = visuals))
            return slots
        }
        val text = when (val e = explainer.explain(ExplainCall(task, file.id, instruction, outputs.flatMap { it.fields }), trace)) {
            is Explained.Text -> e.text
            is Explained.NotShown -> listOfNotNull(line, texts.template(lang, TemplateKind.EXPLAIN_UNAVAILABLE)).joinToString(" ")
        }
        trace.emit(HarnessEvent.Replied(text, visuals = visuals))
        return slots
    }

    private fun canRun(file: WorkflowFile, task: QuestionTask): Boolean = when (gate.canUse(file.featureKey)) {
        GateDecision.Allowed -> true
        is GateDecision.LimitReached -> task.alreadyCounted
        else -> false
    }

    private suspend fun snapshotFor(file: WorkflowFile, task: QuestionTask) =
        file.steps.singleOrNull()?.takeIf {
            file.explain.instruction == null && it.action in SNAPSHOT_ACTIONS && !task.input.locked
        }?.let { snapshot?.current()?.getOrNull() }

    /** Each slot's raw value: the question's (checked against its type), else the last answer's for the same workflow, else the default. */
    private fun slots(
        file: WorkflowFile,
        task: QuestionTask,
    ): Map<String, String> {
        val input = task.input
        val last = task.last?.takeIf { it.id == file.id }?.slots.orEmpty()
        return file.slots.associate { slot ->
            val given = when (val v = task.question.slots[slot.name]) {
                is SlotValue.Id -> checked(slot.slotType, v.id, task)
                is SlotValue.Words -> v.words.takeIf { it.first >= 0 && it.last < input.words.size }?.joinToString(" ") { input.words[it].text }
                SlotValue.SameAsLast -> task.last?.slots?.get(slot.name)
                null -> null
            }
            slot.name to (given ?: last[slot.name] ?: slot.default.orEmpty())
        }
    }

    private fun checked(
        type: SlotType?,
        id: String,
        task: QuestionTask,
    ): String? {
        val input = task.input
        return when (type) {
            SlotType.PERIOD -> id.takeIf { it == StepArgs.THIS || it == StepArgs.LAST }
            SlotType.CATEGORY -> id.takeIf { c -> input.categories.any { it.id == c && !it.archived } }
            SlotType.ACCOUNT -> id.takeIf { a -> input.accounts.any { it.id == a } }
            SlotType.AMOUNT -> input.amounts.firstOrNull { it.id == id }?.value?.minor?.toString()
            SlotType.COUNT -> (
                input.amounts.firstOrNull {
                    it.id == id
                }?.value?.minor?.div(PAISE) ?: id.toLongOrNull()
                )?.takeIf { it in 1..MAX_COUNT }?.toString()
            SlotType.DIRECTION -> id.takeIf { it == "expense" || it == "income" }
            SlotType.WORDS, null -> null
        }
    }

    private companion object {
        val SNAPSHOT_ACTIONS = setOf("streak_status", "safe_to_spend", "days_left_in_period", "get_spending", "budget_pace")
        val STEP_KEY = Regex("""s\d+\..*""")
        const val PAISE = 100L
        const val MAX_COUNT = 20L
    }
}
