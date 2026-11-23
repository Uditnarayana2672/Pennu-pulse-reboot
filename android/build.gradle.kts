plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
}

// ktlint + detekt run over every module from one place: ./gradlew ktlintCheck detekt
allprojects {
    // Feature modules gain tests from Prompt 2 onwards; an empty test task is not a failure.
    tasks.withType<Test>().configureEach { failOnNoDiscoveredTests = false }
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    configure<org.jlleitschuh.gradle.ktlint.KtlintExtension> {
        android.set(true)
        filter {
            exclude { it.file.path.contains("/build/") || it.file.name in setOf("TablerGlyphs.kt", "Entities.kt", "PortedSchema.kt") }
        }
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("config/detekt/detekt.yml"))
    source.setFrom(
        fileTree(".") {
            include("**/src/**/*.kt")
            exclude("**/build/**", "**/TablerGlyphs.kt", "**/entity/Entities.kt", "**/schema/PortedSchema.kt", "**/schemas/**")
        },
    )
    parallel = true
}

// Design guards, part of ./gradlew check: sample data from the comp must not reach production code, and :feature:* / :app use tokens only.
val designGuards =
    listOf(
        "check-no-sample-data" to "scripts/check-no-sample-data.sh",
        "checkTokens" to "tools/check_tokens.sh",
        // S8-C2: speech recognition stays on the phone (P14 part B5).
        "checkNoCloudStt" to "tools/check_no_cloud_stt.sh",
    ).map { (taskName, script) ->
        tasks.register<Exec>(taskName) {
            workingDir = rootDir.parentFile
            commandLine("bash", script)
        }
    }
tasks.register("check") { dependsOn(designGuards) }

// S6-C15: the pretend-plan switcher must not be in a release or internal build. Heavy (three assemblies), so it is not part of
// the default check: run it in CI and before every release.   ./gradlew verifyNoDebugEntitlements
tasks.register<Exec>("verifyNoDebugEntitlements") {
    dependsOn(":app:assembleDebug", ":app:assembleRelease", ":app:assembleInternal")
    workingDir = rootDir.parentFile
    commandLine("bash", "scripts/check-no-debug-entitlements.sh")
}
