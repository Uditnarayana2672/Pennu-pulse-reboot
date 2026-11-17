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

// :core:rules is pure Kotlin like :core:domain (LLD 06, S4-C4): no Android, no DI, no storage. It depends on domain only;
// the app wires its classes with Hilt (@IntoSet bindings live in :app, PP-D78).
dependencies {
    api(project(":core:domain"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
