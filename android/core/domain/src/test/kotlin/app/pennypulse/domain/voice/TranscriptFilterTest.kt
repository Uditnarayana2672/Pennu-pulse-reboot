package app.pennypulse.domain.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TranscriptFilterTest {
    private fun nothing(s: String?) = assertEquals(TranscriptVerdict.NothingHeard, TranscriptFilter.check(s), "'$s'")

    @Test fun emptyAndPunctuationOnlyAreNothing() {
        listOf(null, "", "   ", ".", "...", "?!", "- , -", "।").forEach(::nothing)
    }

    @Test fun bracketedSoundTagsAreNothing() {
        listOf("[Music]", "(music)", "[BLANK_AUDIO]", "[Music] [Applause]", " (silence) ").forEach(::nothing)
    }

    @Test fun knownSilenceHallucinationsAreNothing() {
        listOf(
            "Thank you.", "thank you!", "Thanks for watching!", "Thank you for watching.", "Please subscribe.", "you", "Bye.",
            "Subtitles by the Amara.org community", "Transcribed by",
        ).forEach(::nothing)
    }

    @Test fun everyListedPhraseIsFilteredInAnyCase() {
        TranscriptFilter.KNOWN_SILENCE_PHRASES.forEach { nothing(it.uppercase() + ".") }
    }

    @Test fun realSpeechPassesUntouchedExceptTrimming() {
        listOf("auto 250, dinner 300", "chai 20 aur samosa 30", "चाय बीस रुपये", "₹250 auto", "thank you for the dinner 300").forEach {
            assertEquals(TranscriptVerdict.Heard(it), TranscriptFilter.check("  $it  "))
        }
    }

    @Test fun aNumberAloneIsHeard() {
        assertTrue(TranscriptFilter.check("250") is TranscriptVerdict.Heard)
    }
}
