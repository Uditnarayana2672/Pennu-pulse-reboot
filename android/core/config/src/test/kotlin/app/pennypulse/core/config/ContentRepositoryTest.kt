package app.pennypulse.core.config

import app.pennypulse.domain.content.ContentType
import app.pennypulse.domain.result.PennyResult
import app.pennypulse.domain.rules.BudgetWarningLimits
import app.pennypulse.domain.rules.InsightLimits
import app.pennypulse.domain.rules.MistakeCheckLimits
import app.pennypulse.domain.rules.QuoteLimits
import app.pennypulse.formats.ConfigPayload
import app.pennypulse.formats.ConfigPayloadParser
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Test

/** S4-C5: the content library comes from the signed config, with the copy bundled in the app as the fallback; nothing is ever empty or throws. */
class ContentRepositoryTest {
    private val kit = TestKit()

    @After fun cleanUp() = kit.close()

    private fun quote(id: String, body: String = "A line.") =
        """{"id":"$id","type":"quote","lang":"en","tags":{"situation":["small_leaks"],"tone":"cautionary"},"body":"$body","source":"Penny Pulse"}"""

    private fun wording(id: String) = """{"id":"$id","type":"insight_text","lang":"en","tags":{"situation":["streak"]},"body":"{days} days."}"""

    private fun library(vararg items: String) = """{"version":1,"items":[${items.joinToString(",")}]}"""

    /** A config the app already has (bundled, so no DataStore is involved) carrying [content] (raw JSON, or null for none). */
    private fun repoWith(content: String?, bundledLibrary: String? = library(quote("bundled-q"), wording("bundled-i"))): ContentRepository {
        val extra = content?.let { ""","content":$it""" }.orEmpty()
        val payload = kit.payload(2).removeSuffix("}") + extra + "}"
        val config = ConfigRepository(kit.verifier, kit.cache, kit.state, { kit.signed(payload) }, "test", kit.log)
        return ContentRepository(config) { bundledLibrary }
    }

    private fun ids(repo: ContentRepository, type: ContentType) = repo.items().filter { it.type == type }.map { it.id }

    @Test fun theSignedLibraryIsUsedWhenItHasItems() {
        val repo = repoWith(library(quote("cfg-q"), wording("cfg-i")))
        assertEquals(listOf("cfg-q"), ids(repo, ContentType.QUOTE))
        assertEquals(listOf("cfg-i"), ids(repo, ContentType.INSIGHT_TEXT))
    }

    @Test fun aMissingOrBadSectionFallsBackToTheBundledCopy() {
        listOf(null, """{"version":2,"items":[${quote("cfg-q")}]}""", """"junk"""", """{"version":1,"items":[{"id":"x"}]}""").forEach { bad ->
            val repo = repoWith(bad)
            assertEquals(listOf("bundled-q"), ids(repo, ContentType.QUOTE), "content=$bad")
            assertEquals(listOf("bundled-i"), ids(repo, ContentType.INSIGHT_TEXT), "content=$bad")
        }
    }

    @Test fun eachTypeFallsBackOnItsOwn() {
        // The config only has quotes: insight wording still comes from the bundled copy, so the insight slot is never empty.
        val repo = repoWith(library(quote("cfg-q")))
        assertEquals(listOf("cfg-q"), ids(repo, ContentType.QUOTE))
        assertEquals(listOf("bundled-i"), ids(repo, ContentType.INSIGHT_TEXT))
    }

    @Test fun anUnreadableBundledCopyGivesAnEmptyLibraryNotACrash() {
        assertEquals(emptyList(), repoWith(null, bundledLibrary = null).items())
        val throwing = ConfigRepository(kit.verifier, kit.cache, kit.state, { null }, "test", kit.log)
        assertEquals(emptyList(), ContentRepository(throwing) { error("asset missing") }.items())
    }

    // The source files must say what the code defaults say, so the published numbers are the decided ones (S4-C5).

    private fun source(name: String): ConfigPayload {
        val bytes = File("../../../config/source/$name.json").readBytes()
        return assertIs<PennyResult.Ok<ConfigPayload>>(ConfigPayloadParser.parse(bytes), "$name.json must parse").value
    }

    @Test fun thePublishedLimitsAreTheDecidedDefaults() {
        listOf("prod", "test").forEach { name ->
            val limits = source(name).limits
            assertEquals(MistakeCheckLimits(), ConfigRuleLimits.parse(limits["mistakeCheck"]), name)
            assertEquals(BudgetWarningLimits.DEFAULT, ConfigRuleLimits.parseThresholds(limits["budgetWarning"]), name)
            assertEquals(QuoteLimits(), ConfigRuleLimits.parseQuotes(limits["quotes"]), name)
            assertEquals(InsightLimits(), ConfigRuleLimits.parseInsights(limits["insights"]), name)
            assertTrue(limits.keys.containsAll(setOf("mistakeCheck", "budgetWarning", "quotes", "insights")), name)
        }
    }

    @Test fun theBundledCopyAloneFillsEverySlot() {
        val bundled = File("../../app/src/main/assets/content/bundled.json").readText()
        val repo = ContentRepository(ConfigRepository(kit.verifier, kit.cache, kit.state, { null }, "test", kit.log)) { bundled }
        assertTrue(repo.items().size >= 20, "the bundled copy alone fills every slot")
    }
}
