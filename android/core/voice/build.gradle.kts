import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "app.pennypulse.core.voice"
    compileSdk = 37
    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// The sherpa-onnx AAR is a checked-in copy of the official release (third_party/README.md). A different file fails the build.
val sherpaAarSha256 = "07e042d97f3a6bd5b7fe74d4eef0513dc01a714b16c15a903250095aba43a575"
val verifySherpaAar = tasks.register("verifySherpaAar") {
    val aar = rootProject.file("third_party/maven/com/k2fsa/sherpa/onnx/sherpa-onnx-static-link/2.0.1/sherpa-onnx-static-link-2.0.1.aar")
    inputs.file(aar)
    doLast {
        val actual = MessageDigest.getInstance("SHA-256").digest(aar.readBytes()).joinToString("") { "%02x".format(it) }
        check(actual == sherpaAarSha256) { "sherpa-onnx AAR hash is $actual, expected $sherpaAarSha256 (third_party/README.md)" }
    }
}
tasks.named("preBuild") { dependsOn(verifySherpaAar) }

// Speech adapters (P14 part B, LLD 10). Feature modules never import this module: they see the SpeechInput port from :core:domain.
// No HTTP client here: audio and text never leave the phone (S8-C2).
dependencies {
    api(project(":core:domain"))
    implementation(libs.sherpa.onnx)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
