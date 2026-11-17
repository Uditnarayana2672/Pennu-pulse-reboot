package app.pennypulse.core.config

import app.pennypulse.domain.rules.MistakeCheckLimits
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Test

/** S4-C5 / P9-C5: thresholds come from `limits.mistakeCheck`; anything missing or bad falls back to the decided default. */
class ConfigRuleLimitsTest {
    @Test fun noSectionGivesTheDecidedDefaults() {
        assertEquals(MistakeCheckLimits(3, 70, 3, 20, 3, 4, 5, 5), ConfigRuleLimits.parse(null))
        assertEquals(MistakeCheckLimits(), ConfigRuleLimits.parse(JsonPrimitive("junk")))
    }

    @Test fun goodFieldsAreReadAndBadOnesFallBackOneByOne() {
        val section = Json.parseToJsonElement(
            """{"categorySharePercent": 80, "extraZeroTolerancePercent": 150, "outlierSpreads": "6", "categoryOutlierTimes": 0, "x": 1}""",
        )
        val limits = ConfigRuleLimits.parse(section)
        assertEquals(80, limits.categorySharePercent)
        assertEquals(20, limits.extraZeroTolerancePercent, "a percent over 100 is refused")
        assertEquals(4, limits.outlierSpreads, "a string is not a number")
        assertEquals(5, limits.categoryOutlierTimes, "zero is refused")
        assertEquals(3, limits.categoryMinEntries)
    }
}
