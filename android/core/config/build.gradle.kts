plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "app.pennypulse.core.config"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { buildConfig = true }
    buildTypes {
        // Debug follows the test channel and trusts the dev key; release follows prod and trusts only the prod key (P9 part C).
        debug {
            buildConfigField("String", "CONFIG_CHANNEL", "\"test\"")
            buildConfigField("String", "CONFIG_URL", "\"https://pennypulse.co.in/config/v1/test.json\"")
        }
        release {
            buildConfigField("String", "CONFIG_CHANNEL", "\"prod\"")
            buildConfigField("String", "CONFIG_URL", "\"https://pennypulse.co.in/config/v1/prod.json\"")
        }
        // Testers' build (PP-D76): test channel, trusts dev AND prod keys. Trust is fixed at build time; config can never change it.
        create("internal") {
            initWith(getByName("release"))
            buildConfigField("String", "CONFIG_CHANNEL", "\"test\"")
            buildConfigField("String", "CONFIG_URL", "\"https://pennypulse.co.in/config/v1/test.json\"")
            matchingFallbacks += "release"
        }
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core:domain"))
    implementation(project(":core:formats"))
    implementation(project(":core:entitlements"))
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(project(":core:formats"))
    testImplementation(project(":core:entitlements"))
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.junit)
}
