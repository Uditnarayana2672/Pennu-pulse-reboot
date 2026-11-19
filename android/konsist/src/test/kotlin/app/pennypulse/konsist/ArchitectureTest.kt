package app.pennypulse.konsist

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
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

    // Rule 1 (P8-C3): screens never reach into the data layer. The P8a baseline reached empty in P8 part F and was removed.
    @Test fun featureFilesDoNotImportDataOrDatabase() {
        val featureFiles = production.filter { it.relativePath.startsWith("feature/") }
        assertTrue(featureFiles.isNotEmpty(), "No feature files found: the scope is wrong")
        val problems =
            featureFiles
                .associate { it.relativePath to (it.importsAny(DATA_LAYER) + it.qualifiedReferences()) }
                .filterValues { it.isNotEmpty() }
                .map { (file, imports) ->
                    "$file imports ${imports.joinToString()}. Feature modules must not import core.data or core.database; " +
                        "go through a domain port or an action instead."
                }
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

    // Rule 4 (P8 part G): every action is registered in :app and covered by the catalogue-wide rules (LLD 04 §7).
    @Test fun everyActionIsProvidedAndCoveredByTheCatalogueTest() {
        val actions =
            production.filter { it.relativePath.startsWith("core/actions/") }
                .flatMap { file -> ACTION_CLASS.findAll(file.text).map { it.groupValues[1] } }
                .toSet()
        assertTrue(actions.size > 1, "No action classes found: the pattern is wrong")
        val project = Konsist.scopeFromProject().files.filterNot { "/build/" in it.path }
        fun text(suffix: String) = project.singleOrNull { it.path.endsWith(suffix) }?.text ?: fail("$suffix not found")
        val module = text("app/src/main/kotlin/app/pennypulse/di/ActionsModule.kt")
        val catalogue = text("core/actions/src/test/kotlin/app/pennypulse/core/actions/CatalogueTest.kt")
        val problems =
            actions.sorted().flatMap { name ->
                listOfNotNull(
                    "$name is not provided @IntoSet in ActionsModule".takeUnless { Regex("""\b$name\(""").containsMatchIn(module) },
                    "$name is not constructed in CatalogueTest".takeUnless { Regex("""\b$name\(""").containsMatchIn(catalogue) },
                )
            }
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    // Rule 5 (P8 "done when"): every write in the app goes through ActionExecutor. Screens may hold read ports only; onboarding and
    // the app lock stay outside actions by the approved Phase 0 plan. DataEraser is read for its counts; erasing is an action.
    @Test fun featureCodeNeverHoldsAWritePort() {
        val problems =
            production.filter { it.relativePath.startsWith("feature/") }.flatMap { file ->
                file.importsAny(WRITE_PORTS).map { "${file.relativePath} imports $it" } +
                    file.text.lineSequence().filter { ERASE_CALL.containsMatchIn(it) }.map { "${file.relativePath} erases directly: ${it.trim()}" }
            }
        if (problems.isNotEmpty()) fail("Write through ActionExecutor, never a write port (P8):\n" + problems.joinToString("\n"))
    }

    // Rule 6 (P11 crash fix): Android's ICU regex rejects a bare `{` or `}` that the JVM accepts, so every unit test passes
    // and the phone crashes (TracePanel's `\{[a-z0-9_]+}` closed Ask Penny on open). Braces must be escaped or a quantifier.
    @Test fun regexBracesAreEscapedForAndroid() {
        val problems =
            production.flatMap { file ->
                regexLiterals(file.text).mapNotNull { pattern ->
                    "${file.relativePath}: $pattern".takeIf { strayBrace(pattern) }
                }
            }
        if (problems.isNotEmpty()) fail("Escape literal braces as \\{ and \\} (ICU on Android rejects them bare):\n" + problems.joinToString("\n"))
    }

    @Test fun strayBraceSpotsWhatIcuRejects() {
        assertTrue(strayBrace("""\{[a-z]+}"""))
        assertTrue(strayBrace("""{x}"""))
        assertTrue(!strayBrace("""\{[a-z]+\}|\p{L}{1,2}\d{3}x{2,}"""))
    }

    private fun regexLiterals(text: String): List<String> =
        RAW_REGEX.findAll(text).map { it.groupValues[1] }.toList() +
            QUOTED_REGEX.findAll(text).map { it.groupValues[1].replace("\\\\", "\\") }.toList()

    private fun strayBrace(pattern: String): Boolean = ALLOWED_BRACES.replace(pattern, "").any { it == '{' || it == '}' }

    private companion object {
        val RAW_REGEX = Regex("Regex\\(\"\"\"(.*?)\"\"\"")
        val QUOTED_REGEX = Regex("""Regex\("((?:[^"\\]|\\.)*)"""")

        /** Escapes (including `\p{L}`) and `{n}`, `{n,}`, `{n,m}` quantifiers; whatever brace is left over is stray. */
        val ALLOWED_BRACES = Regex("""\\[pPx]\{[^}]*\}|\\.|\{\d+(,\d*)?\}""")

        val WRITE_PORTS =
            listOf(
                "TransactionWriter",
                "TransactionDeleter",
                "BudgetWriter",
                "AccountWriter",
                "ProfileWriter",
                "SalaryDateChanger",
                "DataExporter",
            ).map { "app.pennypulse.domain.port.$it" } + listOf("app.pennypulse.domain.repo.CategoryWriter", "app.pennypulse.domain.repo.CategoryRepository")
        val ERASE_CALL = Regex("""\.eraseAll\(""")

        val DATA_LAYER = listOf("app.pennypulse.core.data.", "app.pennypulse.core.database.")
        val QUALIFIED_DATA = Regex("""app\.pennypulse\.core\.(data|database)\.[\w.]+""")
        val ACTIONS_FORBIDDEN = listOf("android.", "androidx.", "dagger.", "javax.inject.") + DATA_LAYER

        /** `class X(...) : Action<`, the constructor possibly over several lines, never running into the next class. */
        val ACTION_CLASS = Regex("""class (\w+)\((?:(?!\bclass\b)[^{])*?\)\s*:\s*Action<""")

        val SYSTEM_CLOCK = Regex("""\b(LocalDate|LocalDateTime|Instant)\.now\(\s*\)|System\.currentTimeMillis\(""")
    }
}
