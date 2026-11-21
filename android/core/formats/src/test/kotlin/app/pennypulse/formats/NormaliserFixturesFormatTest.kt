package app.pennypulse.formats

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

/** Normaliser fixture file v1 (docs/formats/normaliser-fixtures.md): the three wave 1 files exist, parse, and hold 100+ cases. */
class NormaliserFixturesFormatTest {
    private fun load(name: String) = checkNotNull(javaClass.classLoader.getResource("normaliser/$name.json")).readText()

    @Test fun eachWave1LanguageHasAFileOfAtLeastAHundredWellFormedCases() {
        for (language in listOf("en", "hinglish", "hi")) {
            val file = NormaliserFixtures.parse(load(language))
            assertEquals(NormaliserFixtures.VERSION, file.v)
            assertEquals(language, file.language)
            assertTrue(file.cases.size >= 100, "$language has ${file.cases.size}")
            file.cases.forEach { c ->
                assertTrue(c.text.isNotBlank())
                assertTrue(Regex("""\d{4}-\d{2}-\d{2}""").matches(c.today), c.text)
                assertTrue((c.amounts + c.computed).all { it > 0 }, c.text)
                assertTrue(c.strong.all { it in c.amounts }, "strong amounts are amounts: ${c.text}")
            }
            assertEquals(file.cases.size, file.cases.map { it.text }.toSet().size, "$language: no duplicate texts")
        }
    }
}
