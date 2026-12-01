package app.pennypulse.domain

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** CLAUDE.md rules 1 and 2, enforced by a failing test rather than by discipline. */
class DomainBoundaryTest {
    private val src = File("src/main/kotlin").takeIf { it.exists() } ?: File("core/domain/src/main/kotlin")
    private val files = src.walkTopDown().filter { it.extension == "kt" }.toList()

    @Test fun sourceTreeIsFound() = assertTrue(files.size > 5, "no sources under ${src.absolutePath}")

    @Test fun domainImportsNoAndroidRoomOrComposeTypes() {
        val banned = Regex("""^import\s+(android|androidx|com\.google\.android|dagger|javax\.inject)\b""", RegexOption.MULTILINE)
        val offenders = files.filter { banned.containsMatchIn(it.readText()) }.map { it.name }
        assertTrue(offenders.isEmpty(), "BOUNDARY VIOLATION: :core:domain must not import Android/Room/Compose: $offenders")
    }

    @Test fun noDoubleOrFloatInMoneyAndBudgetCode() {
        val money = files.filter { f ->
            listOf("/money/", "/budget/", "/period/", "/category/", "/streak/", "/ai/", "/review/", "/debt/").any { f.path.contains(it) }
        }
        val offenders =
            money
                .filter {
                    Regex(
                        """\b(Double|Float)\b|\.toDouble\(|\.toFloat\(""",
                    ).containsMatchIn(it.readText())
                }.map { it.name }
        assertTrue(offenders.isEmpty(), "floating point in money code: $offenders")
    }

    @Test fun noWallClockReadsInDomain() {
        val offenders =
            files
                .filter {
                    Regex(
                        """LocalDate\.now\(\)|LocalDateTime\.now\(\)|Instant\.now\(\)|System\.currentTimeMillis""",
                    ).containsMatchIn(it.readText())
                }.map { it.name }
        assertTrue(offenders.isEmpty(), "time must come from an injected Clock: $offenders")
    }
}
