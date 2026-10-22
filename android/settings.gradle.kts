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
    }
}

rootProject.name = "penny-pulse"

include(":app")
include(":core:domain", ":core:database", ":core:data", ":core:backup", ":core:ui")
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
)
