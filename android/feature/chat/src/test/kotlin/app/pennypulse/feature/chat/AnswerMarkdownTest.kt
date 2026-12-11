package app.pennypulse.feature.chat

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** LLD 24 §21.8 on the screen: bold lead and labels, italic basis line, bullets; plain text stays plain. */
class AnswerMarkdownTest {
    @Test fun `bold lead, bold label, bullets and an italic basis line`() {
        val text = "**Not in full today.**\n\n**Why:** you have less than the bill.\n\n**Options**\n- **EMI:** ₹1,225 in fees.\n- Wait.\n\n*Based on December.*"
        val out = answerAnnotated(text)
        assertEquals("Not in full today.\n\nWhy: you have less than the bill.\n\nOptions\n•  EMI: ₹1,225 in fees.\n•  Wait.\n\nBased on December.", out.text)
        val bold = out.spanStyles.filter { it.item.fontWeight == FontWeight.SemiBold }.map { out.text.substring(it.start, it.end) }
        assertEquals(listOf("Not in full today.", "Why:", "Options", "EMI:"), bold)
        val italic = out.spanStyles.single { it.item.fontStyle == FontStyle.Italic }
        assertEquals("Based on December.", out.text.substring(italic.start, italic.end))
    }

    @Test fun `plain text from an older server is unchanged and a stray star is kept`() {
        assertEquals("Food went up by ₹500.", answerAnnotated("Food went up by ₹500.").text)
        assertEquals("5 * 3 is fine", answerAnnotated("5 * 3 is fine").text)
        assertTrue(answerAnnotated("no markup here").spanStyles.isEmpty())
    }

    @Test fun `a heading in a long answer reads as a bold line without the hashes`() {
        val out = answerAnnotated("## Why\nbecause")
        assertEquals("Why\nbecause", out.text)
        assertEquals(1, out.spanStyles.size)
    }
}
