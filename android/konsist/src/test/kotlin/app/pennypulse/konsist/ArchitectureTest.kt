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

    // Rule 2b (P13 A5): the AI harness (:core:ai, from P13 part C on) is pure Kotlin like :core:actions, so the understanding,
    // privacy floor, validator and router are plain JVM code with no Android, Hilt or data-layer types. Empty until the module exists.
    @Test fun coreAiIsPureKotlin() {
        val problems =
            production.filter { it.relativePath.startsWith("core/ai/") }.mapNotNull { file ->
                file.importsAny(ACTIONS_FORBIDDEN).takeIf { it.isNotEmpty() }?.let { "${file.relativePath} imports ${it.joinToString()}" }
            }
        if (problems.isNotEmpty()) fail(":core:ai must stay pure Kotlin (P13 A5):\n" + problems.joinToString("\n"))
    }

    // Rule 2c (P13 part I): the local-model path is pure Kotlin too; files, memory callbacks and device facts are :app adapters.
    @Test fun coreAiLocalIsPureKotlin() {
        val files = production.filter { it.relativePath.startsWith("core/ailocal/") }
        if (files.isEmpty()) fail(":core:ailocal has no files: the rule would check nothing")
        val problems = files.mapNotNull { file ->
            file.importsAny(ACTIONS_FORBIDDEN).takeIf { it.isNotEmpty() }?.let { "${file.relativePath} imports ${it.joinToString()}" }
        }
        if (problems.isNotEmpty()) fail(":core:ailocal must stay pure Kotlin (P13 part I):\n" + problems.joinToString("\n"))
    }

    // Rule 2d (P14 B5, S8-C2): speech stays on the phone. Only the ON-DEVICE recogniser may be created, and the "prefer offline"
    // flag is no substitute. The literals are built from pieces so this file does not match itself.
    @Test fun noCloudSpeechRecogniser() {
        val banned = Regex("create" + "SpeechRecognizer\\s*\\(|EXTRA_" + "PREFER_OFFLINE")
        val problems = production.filter { banned.containsMatchIn(it.text) }.map { it.relativePath }
        if (problems.isNotEmpty()) {
            fail("The standard speech recogniser may send audio to Google (S8-C2). Use the on-device one only:\n" + problems.joinToString("\n"))
        }
        assertTrue(banned.containsMatchIn("SpeechRecognizer.create" + "SpeechRecognizer(ctx)"), "the rule must spot the banned call")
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

    // Rule 7 (S6-C7, LLD 05 §1): only the gate reads the plan or the entitlement. Screens, actions and the harness ask canUse(key) and
    // react to the GateDecision; there is no `isPro` anywhere. Wiring for the build types (src/debug, src/nonDebug) may name the ports.
    @Test fun onlyTheGateReadsThePlanOrTheEntitlement() {
        val allowed = listOf("core/entitlements/", "core/config/", "app/src/debug/", "app/src/nonDebug/")
        val problems =
            production.filterNot { file -> allowed.any { file.relativePath.startsWith(it) } }.flatMap { file ->
                file.imports.map { it.name }.filter { it in ENTITLEMENT_READERS }.map { "${file.relativePath} imports $it" } +
                    code(file.text).mapIndexedNotNull { index, line ->
                        "${file.relativePath}:${index + 1}: ${line.trim()}".takeIf { readsPlanDirectly(line) }
                    }
            } +
                production.filter {
                    it.relativePath.startsWith("core/entitlements/").not() && it.relativePath.startsWith("core/config/").not()
                }.flatMap { file ->
                    code(file.text).mapIndexedNotNull { index, line ->
                        "${file.relativePath}:${index + 1}: ${line.trim()}".takeIf { IS_PLAN_NAME.containsMatchIn(line) }
                    }
                }
        if (problems.isNotEmpty()) {
            fail(
                "Ask the gate (FeatureGate.canUse) and react to the GateDecision; never read the plan or entitlement yourself:\n" +
                    problems.distinct().joinToString("\n"),
            )
        }
    }

    @Test fun thePlanReadingRuleSpotsWhatItShould() {
        assertTrue(readsPlanDirectly("""if (plan == "pro") showAds()"""))
        assertTrue(readsPlanDirectly("""val paid = tier != "free""""))
        assertTrue(!readsPlanDirectly("""val label = "pro""""))
        assertTrue(IS_PLAN_NAME.containsMatchIn("val isPro = true"))
        assertTrue(IS_PLAN_NAME.containsMatchIn("fun isSubscribed() = x"))
        assertTrue(!IS_PLAN_NAME.containsMatchIn("val isProcessing = true"))
    }

    /** The lines that are code: comments and KDoc are where the rule is explained, not where it is broken. */
    private fun code(text: String): List<String> =
        text.lineSequence().map { if (it.trimStart().let { t -> t.startsWith("//") || t.startsWith("*") || t.startsWith("/*") }) "" else it }.toList()

    private fun readsPlanDirectly(line: String): Boolean = PLAN_COMPARISON.containsMatchIn(line)

    private fun regexLiterals(text: String): List<String> =
        RAW_REGEX.findAll(text).map { it.groupValues[1] }.toList() +
            QUOTED_REGEX.findAll(text).map { it.groupValues[1].replace("\\\\", "\\") }.toList()

    private fun strayBrace(pattern: String): Boolean = ALLOWED_BRACES.replace(pattern, "").any { it == '{' || it == '}' }

    // Rule 2e (P14 F1, S8-C2): audio lives in memory only. Of :core:voice, only the model installer files (they write models/voice) and the
    // device facts may touch files for writing; the speech path (recorder, session, engines, host) may not write or record to a file.
    @Test fun audioIsNeverWrittenToDisk() {
        val installerFiles = setOf("VoiceInstall.kt", "VoiceInstaller.kt", "VoiceSelfTest.kt", "VoiceDevice.kt", "Internals.kt")
        val speechPath = production.filter { it.relativePath.startsWith("core/voice/") && it.relativePath.substringAfterLast('/') !in installerFiles }
        if (speechPath.isEmpty()) fail("No speech-path files found in :core:voice: the rule would check nothing")
        val problems = speechPath.flatMap { file ->
            file.text.lineSequence().mapIndexedNotNull { index, line ->
                if (!line.trimStart().startsWith("import ") &&
                    AUDIO_TO_DISK.containsMatchIn(line)
                ) {
                    "${file.relativePath}:${index + 1}: ${line.trim()}"
                } else {
                    null
                }
            }
        }
        if (problems.isNotEmpty()) fail("Audio must stay in memory (S8-C2). Writing to a file in the speech path:\n" + problems.joinToString("\n"))
        assertTrue(AUDIO_TO_DISK.containsMatchIn("File(dir).writeBytes(pcm)"), "the rule must spot a file write")
        assertTrue(AUDIO_TO_DISK.containsMatchIn("val r = MediaRecorder()"), "the rule must spot a file recorder")
        assertTrue(!AUDIO_TO_DISK.containsMatchIn(".setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)"), "the AudioRecord source constant is fine")
    }

    // Rule 2f (P14 F1, S8-C13): nothing in :core:voice can reach the network. The model download is an :app adapter (HttpModelDelivery).
    @Test fun coreVoiceImportsNoHttpClient() {
        val files = production.filter { it.relativePath.startsWith("core/voice/") }
        if (files.isEmpty()) fail(":core:voice has no files: the rule would check nothing")
        val problems = files.mapNotNull { file ->
            file.importsAny(HTTP_CLIENTS).takeIf { it.isNotEmpty() }?.let { "${file.relativePath} imports ${it.joinToString()}" }
        }
        if (problems.isNotEmpty()) fail(":core:voice must not import an HTTP client (S8-C13):\n" + problems.joinToString("\n"))
    }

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

        /** The types that carry the plan: only the gate, the entitlement module and the build wiring may touch them. */
        val ENTITLEMENT_READERS =
            listOf("EntitlementSource", "EntitlementView", "Entitlement", "EntitlementRepository", "Standing", "Grant", "GrantSource")
                .map { "app.pennypulse.core.entitlements.$it" } + "app.pennypulse.core.entitlements.pick" + "app.pennypulse.core.entitlements.effective"

        /** `isPro`, `isMax`, `isPaid`, `isPremium`, `isSubscribed`: asking the plan instead of the gate. Whole words only. */
        val IS_PLAN_NAME = Regex("""\b(isPro|isMax|isPaid|isPremium|isSubscribed|isSubscriber)\b""")

        /** `plan == "pro"`, `tier != "free"` and the like. */
        val PLAN_COMPARISON = Regex("""\b(plan|tier)\w*\s*[!=]=\s*"(free|pro|max)"""")

        /** Writing audio out: file writers and streams, temp files, the file recorder. Reading models (File as a path) is fine. */
        val AUDIO_TO_DISK =
            Regex(
                """\.(writeBytes|writeText|appendBytes|outputStream|bufferedWriter)\(|FileOutputStream|FileWriter|RandomAccessFile|createTempFile|openFileOutput|MediaRecorder\s*\(|Files\.write""",
            )

        val HTTP_CLIENTS = listOf("java.net", "javax.net", "okhttp3", "retrofit2", "io.ktor", "android.net.http", "org.apache.http", "com.android.volley")

        val SYSTEM_CLOCK = Regex("""\b(LocalDate|LocalDateTime|Instant)\.now\(\s*\)|System\.currentTimeMillis\(""")
    }
}
