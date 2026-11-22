package app.pennypulse.domain.ai

import kotlinx.coroutines.flow.Flow

/**
 * Port: gate 6 (LLD 21 §7.3) and the question-log switch (PP-D60, PP-D91), kept on this phone and never backed up. The first message
 * that would leave the phone waits for the one-time cloud notice; the question log is on until the person turns it off, in the notice
 * or in Settings → Penny AI. Phase 0 answer (g).
 */
interface CloudConsent {
    /** Whether the one-time cloud notice was accepted on this phone. */
    val noticeSeen: Flow<Boolean>

    /** Whether cloud questions may be kept in the anonymous question log. Default on. */
    val questionLog: Flow<Boolean>

    /** The notice was accepted, with the question log as the person left its switch. */
    suspend fun accept(questionLog: Boolean)

    suspend fun setQuestionLog(on: Boolean)
}
