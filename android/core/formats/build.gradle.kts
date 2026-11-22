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

// Frozen file formats (docs/formats). Pure Kotlin: domain (for PennyResult) and kotlinx-serialization only.
dependencies {
    api(project(":core:domain"))
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}

// The tests read the signed-config sources and the bundled content library at run time. Without declaring them, Gradle (and its build
// cache) would call the tests up to date after a change to a template or a workflow and serve an old green result (P13 review fix).
tasks.withType<Test>().configureEach {
    inputs.files(
        file("../../../config/source/test.json"),
        file("../../../config/source/prod.json"),
        file("../../app/src/main/assets/content/bundled.json"),
    ).withPropertyName("contentFiles").withPathSensitivity(PathSensitivity.NONE)
}
