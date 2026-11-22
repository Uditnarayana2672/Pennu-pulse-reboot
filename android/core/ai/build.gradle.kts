plugins {
    alias(libs.plugins.kotlin.jvm)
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
