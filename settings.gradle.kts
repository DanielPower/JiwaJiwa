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
    plugins {
        id("com.android.application") version "8.11.1"
        id("com.android.test") version "8.11.1"
        id("androidx.baselineprofile") version "1.4.1"
        id("org.jetbrains.kotlin.android") version "2.1.20"
        id("org.jetbrains.kotlin.jvm") version "2.1.20"
        id("org.jetbrains.kotlin.plugin.compose") version "2.1.20"
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "jstudy"

include(":core")
// The Android SDK isn't available everywhere (some sandboxes can't reach Google's
// servers), so the pure-Kotlin core can be built and tested on its own with
// ./gradlew -PcoreOnly=true :core:test
if (providers.gradleProperty("coreOnly").orNull != "true") {
    include(":app")
    // Generates the app's baseline profile on a device; see "Baseline profile" in app/AGENTS.md.
    include(":baselineprofile")
}
