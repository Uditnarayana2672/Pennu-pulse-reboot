package app.pennypulse.feature.chat

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Penny's answers in the light Markdown of LLD 24 §21.8: a bold lead and bold labels (`**x**`), an italic basis line (`*x*`), bullets
 * (`- x`) and, in answers over 150 words, headings (`## x`). Anything else stays as plain text, so an answer from an older server
 * reads exactly as before. Uses the text style it is drawn with; weight and slant are the only things it adds (no colour, size or font).
 */
internal fun answerAnnotated(text: String): AnnotatedString = buildAnnotatedString {
    val lines = text.lines()
    lines.forEachIndexed { index, raw ->
        val bullet = BULLET.find(raw)
        val heading = HEADING.find(raw)
        val body = when {
            bullet != null -> raw.removeRange(bullet.range)
            heading != null -> raw.removeRange(heading.range)
            else -> raw
        }
        if (bullet != null) append("•  ")
        if (heading != null) {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { inline(body) }
        } else {
            inline(body)
        }
        if (index < lines.lastIndex) append('\n')
    }
}

private fun AnnotatedString.Builder.inline(text: String) {
    var at = 0
    while (at < text.length) {
        val bold = text.startsWith("**", at)
        val italic = !bold && text[at] == '*' && at + 1 < text.length && text[at + 1] != ' '
        val marker = if (bold) "**" else "*"
        val end = if (bold || italic) text.indexOf(marker, at + marker.length) else -1
        if (end > at + marker.length) {
            val style = if (bold) SpanStyle(fontWeight = FontWeight.SemiBold) else SpanStyle(fontStyle = FontStyle.Italic)
            withStyle(style) { inline(text.substring(at + marker.length, end)) }
            at = end + marker.length
        } else {
            append(text[at])
            at++
        }
    }
}

private val BULLET = Regex("""^\s*[-•]\s+""")
private val HEADING = Regex("""^\s*#{1,3}\s+""")
