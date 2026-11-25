package app.pennypulse.core.ai.playbook

import app.pennypulse.core.ai.tools.ToolCatalog
import app.pennypulse.core.ai.tools.ToolsetSelector
import app.pennypulse.core.ai.workflow.AppVersion
import app.pennypulse.formats.PlaybookFile
import app.pennypulse.formats.PlaybookValidator

/** Port: the playbook files (workflow format v2) the signed config carries. Read on every use, so a config refresh applies at once. */
fun interface PlaybookSource {
    fun files(): List<PlaybookFile>

    companion object {
        val NONE = PlaybookSource { emptyList() }
    }
}

/**
 * The v2 playbooks this app can run. A file is offered only when it validates, its `minAppVersion` is not newer than this app, every
 * opening step and extra tool is a read tool of this build, every step argument is one that tool takes, and every action it may
 * propose is one the loop can turn into review rows. Anything else is skipped, so the question falls back to its v1 workflow. A
 * repeated id keeps the first. v1 files are not here: they keep running through `WorkflowRunner`, unchanged.
 */
class PlaybookLibrary(
    private val source: PlaybookSource,
    private val tools: ToolCatalog,
    private val appVersion: String,
    private val proposable: Set<String> = PROPOSABLE,
) {
    fun all(): List<PlaybookFile> = source.files().distinctBy { it.id }

    fun runnable(id: String): PlaybookFile? = all().firstOrNull { it.id == id }?.takeIf(::canRun)

    fun runnable(): List<PlaybookFile> = all().filter(::canRun)

    fun canRun(file: PlaybookFile): Boolean {
        val reads = tools.descriptors.filter(ToolsetSelector.Companion::offerable).map { it.id }.toSet()
        if (PlaybookValidator.validate(file, reads, proposable).isNotEmpty() || !AppVersion.atLeast(appVersion, file.minAppVersion)) return false
        return file.open.all { step ->
            val accepted = tools.find(step.action)?.args?.map { it.name }.orEmpty().toSet()
            step.args.keys.all { it in accepted }
        }
    }

    companion object {
        /** The write actions a playbook may propose (LLD 22 §14.2): both land as rows in the review form, never as writes. */
        val PROPOSABLE = setOf("set_budget", "copy_budgets_from_last_month")
    }
}
