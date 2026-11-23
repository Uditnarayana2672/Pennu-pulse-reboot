pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // sherpa-onnx is not on Maven Central: a checked-in, hash-verified copy of the official release (third_party/README.md).
        maven {
            url = uri(rootDir.resolve("third_party/maven"))
            content { includeGroup("com.k2fsa.sherpa.onnx") }
        }
    }
}

rootProject.name = "penny-pulse"

include(":app")
include(":core:domain", ":core:formats", ":core:config", ":core:actions", ":core:rules", ":core:database", ":core:data", ":core:backup", ":core:ui")
include(":core:auth", ":core:entitlements", ":core:billing", ":core:aicloud", ":core:ai", ":core:ailocal", ":core:voice")
include(":konsist")
include(":tools:configsigner")
include(
    ":feature:onboarding",
    ":feature:categories",
    ":feature:settings",
    ":feature:accounts",
    ":feature:budget",
    ":feature:add",
    ":feature:records",
    ":feature:analysis",
    ":feature:home",
    ":feature:speak",
    ":feature:chat",
    ":feature:plans",
)
