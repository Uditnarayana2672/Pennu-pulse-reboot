plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// Developer tool, not part of the app. Holds the only code that ever touches a private key (P9-C4).
dependencies {
    implementation(project(":core:formats"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
}

application {
    mainClass.set("app.pennypulse.tools.configsigner.MainKt")
}

// ./gradlew :tools:configsigner:run --args="..." runs from the module folder; relative paths are given from the repo root.
tasks.named<JavaExec>("run") {
    workingDir = rootProject.projectDir.parentFile
}
