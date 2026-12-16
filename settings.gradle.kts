pluginManagement {
    includeBuild("build-logic")
    repositories {
        // why: Google serves only the Android, Google and AndroidX groups, so no other group can resolve from it. Keep this block equal to
        // the google() blocks below and in build-logic/settings.gradle.kts (docs/build-performance.md); nothing checks it.
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        gradlePluginPortal()
        mavenCentral()
    }
}
plugins {
    // why: a machine without the JDK 25 toolchain downloads it (Foojay Disco API) instead of failing; 1.0.0 is the newest release
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    // why: every repository is declared here, so no module adds one that skips the content filters
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // why: same filter as the pluginManagement block above
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        // why: docs/reader.md, jxlatte is published only there; nothing else may resolve from it
        maven("https://jitpack.io") { content { includeModule("com.github.Traneptora", "jxlatte") } }
    }
}
rootProject.name = "tyba"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
include(":extension-api", ":sharedLogic", ":testing", ":architecture", ":sharedUI", ":androidApp", ":desktopApp", ":harness", ":baselineprofile")
