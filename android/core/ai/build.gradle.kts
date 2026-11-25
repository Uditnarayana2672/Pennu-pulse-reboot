plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// :core:ai is the AI harness (LLD 21 §6): pure Kotlin like :core:actions (Konsist `coreAiIsPureKotlin`). It holds the privacy floor
// (P13 part C), the preparer, validator, router, workflow runner and trace; adapters that talk to the network live elsewhere.
dependencies {
    api(project(":core:actions"))
    api(project(":core:formats")) // workflow files and visual specs (P13 part F)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// The tests read the signed-config sources and the bundled content library at run time. Without declaring them, Gradle (and its build
// cache) would call the tests up to date after a change to a template or a workflow and serve an old green result (P13 review fix).
tasks.withType<Test>().configureEach {
    inputs.files(
        file("../../../config/source/test.json"),
        file("../../../config/source/prod.json"),
        fileTree("../../../tests/voice/golden"),
        file("../../../docs/test-plans/golden-agent.jsonl"),
        file("../../app/src/main/assets/content/bundled.json"),
    ).withPropertyName("contentFiles").withPathSensitivity(PathSensitivity.NONE)
}
