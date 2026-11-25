package app.pennypulse.core.ai.harness

import app.pennypulse.domain.ai.Language
import app.pennypulse.domain.content.ContentType
import app.pennypulse.formats.ContentParser
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

/** Review fix: lines read right for one of something ("1 account", "1 दिन बचा है"), in every language, from the shipped library. */
class TextsTest {
    @Test fun aPluralFormPicksTheSingularOnlyForExactlyOne() {
        val line = "You have {n} {n|account|accounts}."
        assertEquals("You have 1 account.", TemplateFill.fill(line, mapOf("n" to "1")))
        assertEquals("You have 2 accounts.", TemplateFill.fill(line, mapOf("n" to "2")))
        assertEquals("You have 0 accounts.", TemplateFill.fill(line, mapOf("n" to "0")))
        assertEquals("You have 11 accounts.", TemplateFill.fill(line, mapOf("n" to "11")), "11 is not 1")
        assertEquals("account", TemplateFill.fill("{n|account|accounts}", mapOf("n" to " 1 ")), "the value is trimmed for the choice")
        assertEquals("the 3 entries", TemplateFill.fill("{n|the entry|the # entries}", mapOf("n" to "3")), "# stands for the value")
        assertEquals("the entry", TemplateFill.fill("{n|the entry|the # entries}", mapOf("n" to "1")))
    }

    @Test fun theVerbCanSitInsideTheForms() {
        val hindi = "इसमें सेव होने वाली {n} एंट्री शामिल नहीं {n|है|हैं}।"
        assertEquals("इसमें सेव होने वाली 1 एंट्री शामिल नहीं है।", TemplateFill.fill(hindi, mapOf("n" to "1")))
        assertEquals("इसमें सेव होने वाली 3 एंट्री शामिल नहीं हैं।", TemplateFill.fill(hindi, mapOf("n" to "3")))
    }

    @Test fun aLineNamingAValueThatIsMissingIsNeverShownHalfFilled() {
        assertNull(TemplateFill.fill("{n} {n|day|days} of {total}", mapOf("n" to "2")))
        assertNull(TemplateFill.fill("{n|day|days}", emptyMap()))
        assertEquals("plain 5", TemplateFill.fill("plain {a}", mapOf("a" to "5")))
    }

    @Test fun theWaitingLineIsRightForOneAndForManyInEveryLanguageEvenWithNoLibrary() {
        val texts = Texts()
        assertEquals("This doesn't include the entry waiting to be saved.", texts.waiting(Language.EN, 1))
        assertEquals("This doesn't include the 2 entries waiting to be saved.", texts.waiting(Language.EN, 2))
        assertEquals("Ismein save hone wali 1 entry shaamil nahi hai.", texts.waiting(Language.HINGLISH, 1))
        assertEquals("Ismein save hone wali 4 entries shaamil nahi hain.", texts.waiting(Language.HINGLISH, 4))
        assertEquals("इसमें सेव होने वाली 1 एंट्री शामिल नहीं है।", texts.waiting(Language.HI, 1))
        assertEquals("इसमें सेव होने वाली 4 एंट्री शामिल नहीं हैं।", texts.waiting(Language.HI, 4))
    }

    /** The old bug behind this: only English had a singular line, so Hinglish and Hindi users got an English sentence for one entry. */
    @Test fun theShippedLibraryGivesHinglishAndHindiUsersTheirOwnLanguageForOneWaitingEntry() {
        val content = ContentParser.parseText(File("../../app/src/main/assets/content/bundled.json").readText())
        val texts = Texts { key, lang -> content.firstOrNull { it.type == ContentType.TEMPLATE && it.lang == lang.stored && key in it.situations }?.body }
        assertEquals("Ismein save hone wali 1 entry shaamil nahi hai.", texts.waiting(Language.HINGLISH, 1))
        assertEquals("इसमें सेव होने वाली 1 एंट्री शामिल नहीं है।", texts.waiting(Language.HI, 1))
        assertEquals("This doesn't include the entry waiting to be saved.", texts.waiting(Language.EN, 1))
    }

    /** Every shipped line that uses a plural form must give a finished sentence for 0, 1 and 2 in its language. */
    @Test fun everyPluralFormInTheShippedLibraryFillsForZeroOneAndTwo() {
        val content = ContentParser.parseText(File("../../app/src/main/assets/content/bundled.json").readText())
        val plural = Regex("""\{([a-z][a-z0-9_.]*)\|[^|\{\}]*\|[^|\{\}]*\}""")
        val slot = Regex("""\{([a-z][a-z0-9_.]*)(?:\|[^|\{\}]*\|[^|\{\}]*)?\}""")
        val lines = content.filter { it.type == ContentType.TEMPLATE && plural.containsMatchIn(it.body) }
        assertTrue(lines.size >= 30, "the singular-sensitive lines of the starting workflows are written with plural forms")
        for (line in lines) {
            for (n in listOf("0", "1", "2")) {
                val values = slot.findAll(line.body).associate { it.groupValues[1] to n }
                val out = TemplateFill.fill(line.body, values)
                assertTrue(out != null && '{' !in out && '|' !in out, "${line.id} with $n: $out")
            }
            val one = TemplateFill.fill(line.body, slot.findAll(line.body).associate { it.groupValues[1] to "1" }).orEmpty()
            val two = TemplateFill.fill(line.body, slot.findAll(line.body).associate { it.groupValues[1] to "2" }).orEmpty()
            assertFalse(one == two.replace("2", "1"), "${line.id}: the singular must differ from the plural, or the form is pointless")
        }
    }

    @Test fun al07MissingLocalisedTemplateFallsBackToEnglish() {
        val texts = Texts(TemplateTexts { _, language -> if (language == Language.EN) "Checked the period" else null })
        assertEquals("Checked the period", texts.line("tmpl.month_summary", Language.HI))
    }
}
