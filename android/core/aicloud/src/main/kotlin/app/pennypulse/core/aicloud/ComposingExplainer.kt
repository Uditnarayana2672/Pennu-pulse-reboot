package app.pennypulse.core.aicloud

import app.pennypulse.core.ai.harness.HarnessEvent
import app.pennypulse.core.ai.harness.RunTrace
import app.pennypulse.core.ai.harness.StepName
import app.pennypulse.core.ai.harness.Stop
import app.pennypulse.core.ai.harness.Where
import app.pennypulse.core.ai.privacy.GroundedNumbers
import app.pennypulse.core.ai.privacy.KeptItem
import app.pennypulse.core.ai.privacy.OutboundLint
import app.pennypulse.core.ai.privacy.OutboundParts
import app.pennypulse.core.ai.privacy.PrivacyFloor
import app.pennypulse.core.ai.privacy.Unmasker
import app.pennypulse.core.ai.response.AdviceSentenceGuard
import app.pennypulse.core.ai.response.BriefBuilder
import app.pennypulse.core.ai.response.BriefFact
import app.pennypulse.core.ai.response.BriefInput
import app.pennypulse.core.ai.response.ClaimSentenceGuard
import app.pennypulse.core.ai.response.ComposeContext
import app.pennypulse.core.ai.response.ComposeRequest
import app.pennypulse.core.ai.response.Composed
import app.pennypulse.core.ai.response.Composer
import app.pennypulse.core.ai.response.FinalAnswer
import app.pennypulse.core.ai.response.Headline
import app.pennypulse.core.ai.response.NumberSentenceGuard
import app.pennypulse.core.ai.response.ResponsePipeline
import app.pennypulse.core.ai.response.SessionThread
import app.pennypulse.core.ai.response.StyleLint
import app.pennypulse.core.ai.workflow.ExplainCall
import app.pennypulse.core.ai.workflow.Explained
import app.pennypulse.core.ai.workflow.Explainer
import app.pennypulse.domain.behaviour.Claim

/**
 * The workflow explanation through the response pipeline (LLD 24 §21, AF27): the same port and the same privacy floor as the old
 * [CloudExplainer], but the answer is composed inside a code-chosen shape (purpose `compose`), checked sentence by sentence and by
 * StyleLint, and falls back to the template version of the shape. When the cloud itself said no (offline, no allowance, locked) the
 * caller still gets [Explained.NotShown] with the stop, so its existing notices keep working. The old explainer stays for old servers.
 */
class ComposingExplainer(
    converse: AiConverse,
    appVersion: AppVersion,
    private val pipeline: (Composer) -> ResponsePipeline,
    private val thread: SessionThread = SessionThread(),
) : Explainer {
    private val cloud = CloudComposer(converse, appVersion)

    override suspend fun explain(
        call: ExplainCall,
        trace: RunTrace,
    ): Explained {
        val task = call.task
        val lang = task.input.language
        val privacy = trace.begin(StepName.PRIVACY, Where.PHONE, "PrivacyFloor.shapeOutbound")
        val shaped = PrivacyFloor.shapeOutbound(
            OutboundParts(text = task.input.text, identity = task.identity, accounts = task.accounts, results = call.results, keepWords = true),
        )
        val turn = thread.asked(shaped.text)
        val facts = shaped.results.mapIndexed { i, r -> BriefFact("f${i + 1}", r.key, text = "${r.key.replace('_', ' ')}: ${r.value}") }
        val input = BriefInput(
            intent = call.workflowId,
            playbookId = call.workflowId,
            language = lang.stored,
            headline = Headline(call.workflowId.uppercase(), text = facts.firstOrNull()?.text),
            facts = facts.drop(1),
            simpleRead = false,
            preferences = listOfNotNull("encouraging only".takeIf { task.profile.encouragingOnly }),
            context = buildList {
                if (task.profile.streakDays > 0) add("logged ${task.profile.streakDays} days in a row")
                if (task.profile.monthsUsing > 0) add("using Penny for ${task.profile.monthsUsing} months")
            },
        )
        val brief = BriefBuilder.build(input, thread, topic = call.workflowId)
        val kept = shaped.kept + KeptItem.BALANCES + KeptItem.OTHER_TRANSACTIONS
        privacy.finish("${kept.size} kinds kept on this phone")
        trace.emit(HarnessEvent.Kept(kept))

        var unavailable: Composed.Unavailable? = null
        val recording = Composer { request: ComposeRequest, context: ComposeContext ->
            cloud.compose(request, context).also { if (it is Composed.Unavailable && unavailable == null) unavailable = it }
        }
        val given = shaped.grounded +
            GroundedNumbers.of(counts = listOf(task.profile.streakDays.toLong(), task.profile.monthsUsing.toLong())) +
            GroundedNumbers.of(texts = listOf(brief.toJson().toString()))
        val guards = listOf(
            AdviceSentenceGuard,
            NumberSentenceGuard(given),
            ClaimSentenceGuard(lang, setOf(Claim.LEDGER, Claim.SAME_DAY), emptyList()),
        )
        val context = ComposeContext(task.requestId, trace) { payload -> OutboundLint.leaks(payload, shaped.table, task.identity) }
        val answer: FinalAnswer = pipeline(recording).answer(brief, thread.render(), context, guards)

        unavailable?.let { u ->
            if (answer.source == FinalAnswer.Source.TEMPLATE && answer.note == u.reason) return Explained.NotShown(u.reason, u.stop as? Stop)
        }
        val filled = Unmasker.fill(answer.text, shaped.table)
        if (filled.unknown.isNotEmpty()) {
            trace.begin(StepName.GUARD, Where.PHONE, "Unmasker.fill").fail("unknown placeholders: ${filled.unknown.joinToString()}")
            return Explained.NotShown("placeholder")
        }
        trace.emit(HarnessEvent.Swapped(Unmasker.swaps(answer.text, shaped.table)))
        trace.begin(StepName.GUARD, Where.PHONE, "ResponsePipeline").finish("${answer.source.name.lowercase()} ${answer.note.orEmpty()}".trim())
        thread.found(turn, StyleLint.lead(answer.text))
        return Explained.Text(filled.text.trim())
    }
}
