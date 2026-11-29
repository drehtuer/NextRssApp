pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "NextRss"

// :domain and :nextcloud are plain Kotlin/JVM: no Android API can be used there (design.md §1).
include(":domain", ":nextcloud", ":data", ":app")
