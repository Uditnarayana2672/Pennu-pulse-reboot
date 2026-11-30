package app.pennypulse.core.ai.memory

import app.pennypulse.core.ai.harness.ContextSnapshot
import app.pennypulse.core.ai.prepare.PrepareRequest
import app.pennypulse.core.ai.prepare.Preparer
import app.pennypulse.core.ai.privacy.AgentPrivacy
import app.pennypulse.core.ai.privacy.Held
import app.pennypulse.domain.chat.ChatMessage
import app.pennypulse.domain.chat.ChatRole
import app.pennypulse.domain.chat.ChatSummary
import app.pennypulse.domain.memory.MemoryValue
import app.pennypulse.domain.memory.PLACEHOLDER

// What Penny's two background calls share (summarise and reflect): how a chat's messages are masked before they leave the phone,
// and how a summary that comes back is kept.

/** The relay refuses bodies over 64 KB, and Devanagari takes three bytes a character; about 6,000 tokens of text. */
internal const val MAX_CALL_BYTES = 40_000
internal const val MAX_MESSAGE = 4_000

/** About 600 tokens (LLD 22 §9.5). */
internal const val MAX_SUMMARY = 2_400

/** One message as it may be sent. A person has to be found ([findPeople]) before any message is masked. */
internal fun AgentPrivacy.maskMessage(message: ChatMessage, snapshot: ContextSnapshot): String {
    val text = message.text.take(MAX_MESSAGE)
    if (message.role != ChatRole.USER) return maskAnswer(text)
    return maskStatement(Preparer.prepare(PrepareRequest(text, snapshot.language, snapshot.today, snapshot.categories, snapshot.accounts)))
}

internal fun AgentPrivacy.value(placeholder: String): MemoryValue? = when (val held = resolve(placeholder)) {
    is Held.Amount -> MemoryValue(minor = held.money.minor)
    is Held.Text -> MemoryValue(text = held.text)
    null -> null
}

/** [masked] with what its placeholders stand for beside it; null when it holds one this request never sent. */
internal fun AgentPrivacy.summaryOf(masked: String): ChatSummary? {
    val names = PLACEHOLDER.findAll(masked).map { it.value.removeSurrounding("{", "}") }.toSet()
    val found = names.mapNotNull { name -> value(name)?.let { name to it } }.toMap()
    return if (masked.isNotEmpty() && found.size == names.size) ChatSummary(masked, found) else null
}
