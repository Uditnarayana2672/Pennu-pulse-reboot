package app.pennypulse.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Architecture rules the compiler cannot see (P8a, LLD 01, LLD 19). Only what DomainBoundaryTest and
 * tools/check_tokens.sh do not already enforce: domain purity, money types, domain clock calls and
 * design tokens stay there.
 */
class ArchitectureTest {
    private val production: List<KoFileDeclaration> =
        Konsist.scopeFromProduction().files.filterNot { "/build/" in it.path }

    private val KoFileDeclaration.relativePath: String get() = projectPath.removePrefix("/")

    private fun KoFileDeclaration.importsAny(prefixes: List<String>): List<String> =
        imports.map { it.name }.filter { name -> prefixes.any { name.startsWith(it) } }

    /** A fully qualified `app.pennypulse.core.data.X` in code couples just like an import (P8 part A found one). */
    private fun KoFileDeclaration.qualifiedReferences(): List<String> =
        text.lineSequence().filterNot { it.trimStart().startsWith("import ") }
            .flatMap { line -> QUALIFIED_DATA.findAll(line).map { it.value } }.toList()

    // Rule 1 (P8-C3): screens never reach into the data layer, except the shrinking baseline.
    @Test fun featureFilesDoNotImportDataOrDatabaseOutsideTheBaseline() {
        val baseline =
            File(System.getProperty("konsist.baseline"))
                .readLines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .toSet()
        val featureFiles = production.filter { it.relativePath.startsWith("feature/") }
        assertTrue(featureFiles.isNotEmpty(), "No feature files found: the scope is wrong")

        val violators =
            featureFiles
                .associate { it.relativePath to (it.importsAny(DATA_LAYER) + it.qualifiedReferences()) }
                .filterValues { it.isNotEmpty() }

        val newCoupling = violators.filterKeys { it !in baseline }
        val cleaned = baseline - violators.keys
        val problems =
            newCoupling.map { (file, imports) ->
                "$file imports ${imports.joinToString()}. Feature modules must not import core.data or core.database; " +
                    "go through a domain port or an action instead."
            } +
                cleaned.map { "$it no longer imports core.data or core.database: remove it from konsist/konsist-baseline.txt" }
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    // Rule 2 (P8-C2): :core:actions is pure Kotlin and knows nothing about storage or DI.
    @Test fun coreActionsIsPureKotlin() {
        val actions = production.filter { it.relativePath.startsWith("core/actions/") }
        assertTrue(actions.isNotEmpty(), "No :core:actions files found: the scope is wrong")
        val problems =
            actions.mapNotNull { file ->
                file.importsAny(ACTIONS_FORBIDDEN).takeIf { it.isNotEmpty() }?.let { "${file.relativePath} imports ${it.joinToString()}" }
            }
        if (problems.isNotEmpty()) fail(":core:actions must stay pure Kotlin (P8-C2):\n" + problems.joinToString("\n"))
    }

    // Rule 3 (CLAUDE.md rule 5): time comes from the injected Clock. :core:domain is covered by DomainBoundaryTest.
    @Test fun noSystemClockCallsOutsideDomain() {
        val problems =
            production
                .filterNot { it.relativePath.startsWith("core/domain/") }
                .flatMap { file ->
                    file.text.lineSequence().mapIndexedNotNull { index, line ->
                        if (SYSTEM_CLOCK.containsMatchIn(line)) "${file.relativePath}:${index + 1}: ${line.trim()}" else null
                    }
                }
        if (problems.isNotEmpty()) {
            fail("Use the injected Clock (LocalDate.now(clock), Instant.now(clock)) instead of the system clock:\n" + problems.joinToString("\n"))
        }
    }

    private companion object {
        val DATA_LAYER = listOf("app.pennypulse.core.data.", "app.pennypulse.core.database.")
        val QUALIFIED_DATA = Regex("""app\.pennypulse\.core\.(data|database)\.[\w.]+""")
        val ACTIONS_FORBIDDEN = listOf("android.", "androidx.", "dagger.", "javax.inject.") + DATA_LAYER
        val SYSTEM_CLOCK = Regex("""\b(LocalDate|LocalDateTime|Instant)\.now\(\s*\)|System\.currentTimeMillis\(""")
    }
}
