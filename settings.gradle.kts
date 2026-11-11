pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Libraries fetched by tools/fetch-maven.cjs when Gradle cannot download them itself
        // (HTTPS scanning of the antivirus); not in Git.
        maven(uri("$rootDir/.local-maven"))
        google()
        mavenCentral()
        // Only for LiveKit's audio routing library (Bluetooth/speaker), which is published there.
        maven("https://jitpack.io") { content { includeGroup("com.github.davidliu") } }
    }
}

rootProject.name = "TrafficJam"
include(":app")
