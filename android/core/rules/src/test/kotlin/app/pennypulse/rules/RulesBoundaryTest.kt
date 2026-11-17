package app.pennypulse.rules

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** S4-C4 / CLAUDE.md rules 1, 2, 5: :core:rules is pure Kotlin, has no floating point and never reads the wall clock. */
class RulesBoundaryTest {
    private val src = File("src/main/kotlin").takeIf { it.exists() } ?: File("core/rules/src/main/kotlin")
    private val files = src.walkTopDown().filter { it.extension == "kt" }.toList()

    @Test fun sourceTreeIsFound() = assertTrue(files.size >= 3, "no sources under ${src.absolutePath}")

    @Test fun noAndroidDiOrStorage() {
        val banned = Regex("""^import\s+(android|androidx|com\.google\.android|dagger|javax\.inject|app\.pennypulse\.core)\b""", RegexOption.MULTILINE)
        val offenders = files.filter { banned.containsMatchIn(it.readText()) }.map { it.name }
        assertTrue(offenders.isEmpty(), ":core:rules must stay pure Kotlin: $offenders")
    }

    @Test fun noFloatingPointAndNoWallClock() {
        val banned = Regex("""\b(Double|Float)\b|\.toDouble\(|\.toFloat\(|LocalDate\.now\(\)|Instant\.now\(\)|System\.currentTimeMillis""")
        val offenders = files.filter { banned.containsMatchIn(it.readText()) }.map { it.name }
        assertTrue(offenders.isEmpty(), "floating point or wall clock in :core:rules: $offenders")
    }
}
