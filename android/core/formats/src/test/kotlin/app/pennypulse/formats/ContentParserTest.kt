package app.pennypulse.formats

import app.pennypulse.domain.content.ContentTone
import app.pennypulse.domain.content.ContentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

/** C1 (S4-C5, P9-C6): the content section reads what is valid, skips what is not, and never throws. */
class ContentParserTest {
    private fun parse(json: String) = ContentParser.parse(Json.parseToJsonElement(json))

    private fun quote(id: String = "q1", extra: String = "") =
        """{"id":"$id","type":"quote","lang":"en","tags":{"situation":["small_leaks"],"tone":"cautionary"},"body":"A line.","source":"Penny Pulse"$extra}"""

    @Test fun aValidLibraryIsRead() {
        val items = parse(
            """{"version":1,"items":[${quote()},
            {"id":"i1","type":"insight_text","lang":"EN","tags":{"situation":["streak"]},"body":"{days} days."},
            {"id":"t1","type":"tip","lang":"hi","tags":{"situation":["wait"]},"body":"Tip."}]}""",
        )
        assertEquals(listOf("q1", "i1", "t1"), items.map { it.id })
        val q = items.first()
        assertEquals(ContentType.QUOTE, q.type)
        assertEquals(ContentTone.CAUTIONARY, q.tone)
        assertEquals(listOf("small_leaks"), q.situations)
        assertEquals("Penny Pulse", q.source)
        assertEquals("en", items[1].lang, "language codes are lower-cased")
        assertNull(items[1].tone)
    }

    @Test fun aSectionThatIsNotVersionOneOrNotAnObjectGivesNothing() {
        assertEquals(emptyList(), parse("""{"version":2,"items":[${quote()}]}"""))
        assertEquals(emptyList(), parse("""{"items":[${quote()}]}"""))
        assertEquals(emptyList(), parse("""{"version":"1","items":[${quote()}]}"""))
        assertEquals(emptyList(), parse("""[1,2]"""))
        assertEquals(emptyList(), parse("""{"version":1,"items":"nope"}"""))
        assertEquals(emptyList(), ContentParser.parse(null))
    }

    @Test fun aBadItemIsSkippedAndTheRestApplies() {
        val items = parse(
            """{"version":1,"items":[
            ${quote("ok")},
            {"id":"","type":"quote","lang":"en","tags":{"situation":["x"],"tone":"cautionary"},"body":"No id.","source":"S"},
            {"id":"no-source","type":"quote","lang":"en","tags":{"situation":["x"],"tone":"cautionary"},"body":"Unattributed."},
            {"id":"blank-source","type":"quote","lang":"en","tags":{"situation":["x"],"tone":"cautionary"},"body":"Blank.","source":"  "},
            {"id":"no-tone","type":"quote","lang":"en","tags":{"situation":["x"]},"body":"Toneless.","source":"S"},
            {"id":"bad-tone","type":"quote","lang":"en","tags":{"situation":["x"],"tone":"angry"},"body":"Angry.","source":"S"},
            {"id":"no-situation","type":"insight_text","lang":"en","tags":{},"body":"Nowhere."},
            {"id":"empty-body","type":"insight_text","lang":"en","tags":{"situation":["x"]},"body":"   "},
            {"id":"long","type":"insight_text","lang":"en","tags":{"situation":["x"]},"body":"${"x".repeat(ContentParser.MAX_BODY + 1)}"},
            {"id":"wrong-types","type":"quote","lang":5,"tags":"x","body":[],"source":{}},
            "not an object", 7, null,
            {"id":"fine","type":"insight_text","lang":"en","tags":{"situation":["streak"]},"body":"{days} days."}]}""",
        )
        assertEquals(listOf("ok", "fine"), items.map { it.id })
    }

    @Test fun aFutureTypeIsIgnoredNotAnError() {
        val items = parse(
            """{"version":1,"items":[
            {"id":"l1","type":"lesson","lang":"en","tags":{"situation":["sip"]},"body":"What is an SIP?"},
            {"id":"a1","type":"ad","lang":"en","tags":{"situation":["home"]},"body":"Sponsored","plans":["free"],"window":{}},
            ${quote()}]}""",
        )
        assertEquals(listOf("q1"), items.map { it.id })
    }

    @Test fun aRepeatedIdKeepsTheFirstAndUnknownFieldsAreIgnored() {
        val withExtras = quote("a", ",\"window\":{\"from\":\"2026-12-01\"},\"plans\":[\"free\"]")
        val items = parse("{\"version\":1,\"unknown\":1,\"items\":[$withExtras,${quote("a")}]}")
        assertEquals(1, items.size)
    }

    @Test fun parseTextSurvivesGarbageAndAMissingFile() {
        assertEquals(emptyList(), ContentParser.parseText(null))
        assertEquals(emptyList(), ContentParser.parseText("not json at all"))
        assertEquals(emptyList(), ContentParser.parseText("[1]"))
        assertTrue(ContentParser.parseText("""{"version":1,"items":[${quote()}]}""").isNotEmpty())
    }

    @Test fun theNumberOfItemsIsCapped() {
        val many = (1..ContentParser.MAX_ITEMS + 50).joinToString(",") { quote("q$it") }
        assertEquals(ContentParser.MAX_ITEMS, parse("""{"version":1,"items":[$many]}""").size)
    }
}
