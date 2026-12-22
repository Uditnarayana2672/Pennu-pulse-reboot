import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val releaseSigning = Properties().apply {
    val config = rootProject.file("signing.properties")
    if (config.exists()) config.inputStream().use(::load)
}
val hasReleaseSigning = listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all { !releaseSigning.getProperty(it).isNullOrBlank() }

android {
    namespace = "app.pennypulse"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.pennypulse"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "0.3.0"
        // sherpa-onnx ships native code for four ABIs (~100 MB); phones that can run the voice model are 64-bit ARM (S8-C6, Phase 0 d).
        ndk { abiFilters += "arm64-v8a" }
        // The thin server and the Google "Web" OAuth client the sign-in token is for. Both are public values.
        // The client id is set in gradle.properties (pennypulse.googleWebClientId); empty = sign-in not set up yet.
        buildConfigField("String", "SERVER_URL", "\"https://snrkfyncxakbkgjfbxxy.supabase.co/functions/v1\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${providers.gradleProperty("pennypulse.googleWebClientId").orElse("").get()}\"")
    }
    signingConfigs {
        if (hasReleaseSigning) {
            create("production") {
                storeFile = file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("production")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // For testers (PP-D76): built and signed like release, but follows the test config channel and also trusts the dev key.
        create("internal") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
        }
    }
    sourceSets {
        // Release and internal builds share what debug swaps out (DebugEntitlements exists only in src/debug, S6-C15).
        getByName("release").kotlin.directories.add("src/nonDebug/kotlin")
        getByName("internal").kotlin.directories.add("src/nonDebug/kotlin")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true // BUILD_TYPE gates Settings → Internal testing (step 5)
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core:domain"))
    // The text model runtime (Udit, 19 Dec 2026): MediaPipe LLM Inference for Qwen2.5-0.5B-Instruct on the phone.
    implementation(libs.mediapipe.genai)
    implementation(project(":core:actions"))
    implementation(project(":core:rules"))
    implementation(project(":core:ui"))
    implementation(project(":core:data"))
    implementation(project(":core:database"))
    implementation(project(":core:backup"))
    implementation(project(":core:config"))
    implementation(project(":core:auth"))
    implementation(project(":core:ai"))
    implementation(project(":core:aicloud"))
    implementation(project(":core:ailocal"))
    implementation(project(":core:voice"))
    implementation(project(":core:entitlements"))
    implementation(project(":core:billing"))
    implementation(project(":core:formats"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:categories"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:accounts"))
    implementation(project(":feature:budget"))
    implementation(project(":feature:add"))
    implementation(project(":feature:records"))
    implementation(project(":feature:analysis"))
    implementation(project(":feature:home"))
    implementation(project(":feature:speak"))
    implementation(project(":feature:chat"))
    implementation(project(":feature:plans"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.hilt.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
