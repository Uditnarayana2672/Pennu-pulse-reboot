package app.pennypulse.core.ai.harness

import app.pennypulse.domain.gate.Channel
import kotlin.test.Test
import kotlin.test.assertEquals

class UserMessageChannelTest {
    @Test
    fun `a message with no channel is typed chat, so every existing caller is unchanged`() {
        assertEquals(Channel.CHAT, UserMessage("auto 250").channel)
        assertEquals(UserMessage("auto 250", false, Channel.CHAT), UserMessage("auto 250"))
    }

    @Test
    fun `a spoken message carries the voice channel`() {
        assertEquals(Channel.VOICE, UserMessage("auto 250", channel = Channel.VOICE).channel)
    }
}
