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

// :core:ailocal is the local-model path (P13 part I, LLD 15, LLD 21 §5.3): the runtime port, the model host, the local Understander
// adapter, the device check, install and self-test. Pure Kotlin like :core:ai (Konsist `coreAiLocalIsPureKotlin`); the Android
// pieces (files, memory callbacks, device facts) are adapters in :app. No model runtime library yet (Phase 0 answer b).
dependencies {
    api(project(":core:ai"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
