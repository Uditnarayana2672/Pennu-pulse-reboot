package app.pennypulse.core.ai.harness

import app.pennypulse.domain.chat.CloudDetail
import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.StepStatus
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep

/**
 * Folds one message's [HarnessEvent]s, in the order they happened, into the [Trace] the chat draws and stores (PP-D68, S7-C11). It works
 * on a run that has not ended too, so the live trace is the same fold over the events so far: a step with no end yet is RUNNING.
 *
 * - One step per [HarnessEvent.StepStarted]; its end sets the status, the result line and the real time.
 * - [HarnessEvent.StepData] belongs to the step running when it was emitted.
 * - [HarnessEvent.Sent] and [HarnessEvent.Kept] belong to the next cloud step (they are reported just before the call). After
 *   [HarnessEvent.Retrying] the next cloud step is the retry: it sends the same payload again, so it carries the failed one's detail.
 * - The cloud's reply, the swapped placeholders, the number guard and the model's reasoning lines belong to the last cloud step.
 */
object TraceRecorder {
    fun fold(events: List<HarnessEvent>): Trace? {
        if (events.none { it is HarnessEvent.StepStarted }) return null
        val folder = Folder()
        events.forEach(folder::take)
        val total = events.filterIsInstance<HarnessEvent.Done>().lastOrNull()?.totalMs ?: 0L
        val sent = events.filterIsInstance<HarnessEvent.Sent>().lastOrNull()?.payload
        val kept = events.filterIsInstance<HarnessEvent.Kept>().flatMap { it.items }.distinct().map { it.name }
        return Trace(folder.steps, total, sent, kept)
    }

    /** The steps so far, and what is waiting for the next cloud step. */
    private class Folder {
        val steps = mutableListOf<TraceStep>()
        private val ids = mutableListOf<Int>()
        private var pending: CloudDetail? = null
        private var goal: String? = null
        private var retrying = false

        fun take(e: HarnessEvent) {
            when (e) {
                is HarnessEvent.StepStarted -> start(e)
                is HarnessEvent.Goal -> goal = e.title
                HarnessEvent.Retrying -> retrying = true
                is HarnessEvent.StepFinished -> update(ids.indexOf(e.stepId)) { it.copy(status = StepStatus.DONE, result = e.result, ms = e.elapsedMs) }
                is HarnessEvent.StepFailed -> update(ids.indexOf(e.stepId)) { it.copy(status = StepStatus.FAILED, result = e.reason, ms = e.elapsedMs) }
                is HarnessEvent.StepData -> update(steps.indexOfLast { it.status == StepStatus.RUNNING }) { it.copy(data = it.data + e.rows) }
                is HarnessEvent.Sent -> pending = (pending ?: CloudDetail(e.payload)).copy(sent = e.payload)
                is HarnessEvent.Kept -> pending = (pending ?: CloudDetail("")).let { p -> p.copy(kept = (p.kept + e.items.map { it.name }).distinct()) }
                is HarnessEvent.CloudReply -> updateCloud { it.copy(reply = e.text) }
                is HarnessEvent.Swapped -> updateCloud { it.copy(swaps = it.swaps + e.rows) }
                is HarnessEvent.Guarded -> updateCloud { it.copy(checked = e.checked, invented = e.invented) }
                is HarnessEvent.Reasoning -> update(lastCloud().takeIf { it >= 0 } ?: steps.lastIndex) {
                    if (e.onPhone) {
                        it.copy(notes = it.notes + e.text)
                    } else {
                        it.copy(
                            reasoning =
                            it.reasoning + e.text,
                        )
                    }
                }
                else -> Unit
            }
        }

        private fun start(e: HarnessEvent.StepStarted) {
            val cloud = e.where == Where.CLOUD
            val retry = cloud && retrying
            val detail = when {
                !cloud -> null
                pending != null -> pending
                retry -> steps.getOrNull(lastCloud())?.cloud?.copy(reply = null)
                else -> null
            }
            if (cloud) {
                pending = null
                retrying = false
            }
            ids += e.stepId
            steps += TraceStep(
                name = e.name.key,
                place = if (cloud) StepPlace.CLOUD else StepPlace.PHONE,
                tool = e.tool,
                status = StepStatus.RUNNING,
                cloud = detail,
                retry = retry,
                goal = goal,
            )
        }

        private fun lastCloud() = steps.indexOfLast { it.place == StepPlace.CLOUD }

        private fun update(
            i: Int,
            change: (TraceStep) -> TraceStep,
        ) {
            if (i >= 0) steps[i] = change(steps[i])
        }

        private fun updateCloud(change: (CloudDetail) -> CloudDetail) = update(lastCloud()) { s -> s.cloud?.let { s.copy(cloud = change(it)) } ?: s }
    }
}
