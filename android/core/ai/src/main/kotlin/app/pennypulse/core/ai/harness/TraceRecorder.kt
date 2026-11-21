package app.pennypulse.core.ai.harness

import app.pennypulse.domain.chat.StepPlace
import app.pennypulse.domain.chat.Trace
import app.pennypulse.domain.chat.TraceStep

/**
 * Folds one message's [HarnessEvent]s into the stored [Trace] (PP-D68): one step per real step, in order, with its result line; what
 * was sent and what was kept. Part H grows the stored shape (status, time per step); until then it fits the existing one.
 */
object TraceRecorder {
    fun fold(events: List<HarnessEvent>): Trace? {
        val starts = events.filterIsInstance<HarnessEvent.StepStarted>()
        if (starts.isEmpty()) return null
        val ends = events.mapNotNull {
            when (it) {
                is HarnessEvent.StepFinished -> it.stepId to it.result
                is HarnessEvent.StepFailed -> it.stepId to it.reason
                else -> null
            }
        }.toMap()
        val steps = starts.map { s ->
            TraceStep(s.name.key, if (s.where == Where.CLOUD) StepPlace.CLOUD else StepPlace.PHONE, s.tool, ends[s.stepId])
        }
        val total = events.filterIsInstance<HarnessEvent.Done>().lastOrNull()?.totalMs ?: 0L
        val sent = events.filterIsInstance<HarnessEvent.Sent>().lastOrNull()?.payload
        val kept = events.filterIsInstance<HarnessEvent.Kept>().flatMap { it.items }.distinct().map { it.name }
        return Trace(steps, total, sent, kept)
    }
}
