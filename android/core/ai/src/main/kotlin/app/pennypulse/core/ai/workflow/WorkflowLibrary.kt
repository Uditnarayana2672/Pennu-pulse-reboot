package app.pennypulse.core.ai.workflow

import app.pennypulse.core.actions.ActionCatalog
import app.pennypulse.core.ai.harness.WorkflowCatalog
import app.pennypulse.core.ai.harness.WorkflowInfo
import app.pennypulse.core.ai.playbook.PlaybookLibrary
import app.pennypulse.core.ai.prepare.WorkflowCard
import app.pennypulse.formats.WorkflowFile
import app.pennypulse.formats.WorkflowValidator

/** Port: the workflow files the signed config carries (PP-D59). Read on every use, so a config refresh applies at once. */
fun interface WorkflowSource {
    fun files(): List<WorkflowFile>

    companion object {
        val NONE = WorkflowSource { emptyList() }
    }
}

/**
 * The workflows this app can run (LLD 21 §10.2-§10.3, S7-C9): a file is offered only when it validates, its `minAppVersion` is not
 * newer than this app, every step's action exists in the catalogue and has a binding here, and it says how it answers. Anything
 * else is skipped, so the question goes to "I can't answer that yet" (R11 later sends it to planning). A repeated id keeps the first.
 */
class WorkflowLibrary(
    private val source: WorkflowSource,
    private val catalog: ActionCatalog,
    private val appVersion: String,
    private val playbooks: PlaybookLibrary? = null,
) : WorkflowCatalog {
    fun all(): List<WorkflowFile> = source.files().distinctBy { it.id }

    fun runnable(): List<WorkflowFile> = all().filter(::canRun)

    fun runnable(id: String): WorkflowFile? = all().firstOrNull { it.id == id }?.takeIf(::canRun)

    /** The shortlist's input (LLD 21 §10.2): every runnable workflow with its example questions in every language. */
    fun cards(): List<WorkflowCard> = (
        playbooks?.runnable().orEmpty().map { WorkflowCard(it.id, it.examples) } +
            runnable().map { WorkflowCard(it.id, it.examples) }
        ).distinctBy { it.id }

    override fun find(id: String): WorkflowInfo? =
        playbooks?.runnable(id)?.let { WorkflowInfo(id, it.featureKey, true) }
            ?: all().firstOrNull { it.id == id }?.let { WorkflowInfo(it.id, it.featureKey, canRun(it)) }

    fun canRun(file: WorkflowFile): Boolean {
        val known = catalog.all().flatMap { spec -> listOf(spec.name.value) + spec.aliases.map { it.value } }.toSet()
        return WorkflowValidator.validate(file, known).isEmpty() &&
            AppVersion.atLeast(appVersion, file.minAppVersion) &&
            file.steps.all { WorkflowBindings.of(it.action) != null } &&
            (file.explain.template != null || file.explain.instruction != null)
    }
}

/** `1.2.3` style versions, compared number by number; a missing part counts as 0, a blank minimum always passes. */
object AppVersion {
    fun atLeast(
        app: String,
        minimum: String,
    ): Boolean {
        if (minimum.isBlank()) return true
        val a = parts(app)
        val m = parts(minimum)
        for (i in 0 until maxOf(a.size, m.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = m.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return true
    }

    private fun parts(v: String): List<Int> = v.substringBefore('-').split('.').map { p -> p.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
}
