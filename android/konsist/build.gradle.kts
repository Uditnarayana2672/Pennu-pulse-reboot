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

// Architecture tests only (P8a, PP-D74). Nothing here ships; Konsist is a test dependency.
dependencies {
    testImplementation(libs.konsist)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}

tasks.test {
    val baseline = layout.projectDirectory.file("konsist-baseline.txt")
    systemProperty("konsist.baseline", baseline.asFile.absolutePath)
    // The rules read source files Gradle does not otherwise know about; declare them so the task reruns when they change.
    inputs.file(baseline)
    inputs.files(
        rootProject.fileTree(rootDir) {
            include("**/src/main/**/*.kt")
            exclude("**/build/**")
        },
    ).withPropertyName("productionSources")
}
