package app.pennypulse.core.ai.tools

import app.pennypulse.domain.behaviour.Analysis
import app.pennypulse.domain.behaviour.QuestionFrame

/**
 * The question frame handed to `diagnose_spending` on the phone (P17 part F). It travels beside the tool's arguments, never in them:
 * "without that dinner" excludes entry ids, and arguments go to the model while entry ids never leave the phone (S11-C16).
 * [said] are the findings already told; [more] asks for the next ones ("Tell me more").
 */
data class BehaviourRequest(val frame: QuestionFrame, val said: Set<String> = emptySet(), val more: Boolean = false)

/**
 * The engine's complete local answer (SB3), kept on the phone: its [lines] with amounts as references, what has now been [said] in
 * the thread, and what this answer itself [told].
 */
data class BehaviourAnswer(val analysis: Analysis, val lines: List<String>, val said: Set<String>, val more: Boolean, val told: Set<String> = said)
