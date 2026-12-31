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
        // why: docs/reader.md, jxlatte is published only on JitPack and nothing else may resolve from it; exclusive, so Gradle never asks
        // Maven Central for it first, where a 429 disables Central for the rest of the build
        exclusiveContent {
            forRepository { maven("https://jitpack.io") }
            filter { includeModule("com.github.Traneptora", "jxlatte") }
        }
        mavenCentral()
    }
}
rootProject.name = "tyba"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
include(":extension-api", ":core:sharedLogic", ":testing", ":architecture", ":app:ui-core", ":app:feature:reader", ":app:feature:player", ":app:feature:subscriptions", ":app:feature:settings", ":app:sharedUI", ":app:androidApp", ":app:desktop-webview", ":app:desktopApp", ":harness", ":baselineprofile")
// why: only -Pios adds the iOS app, so no other build downloads the Kotlin/Native compiler; a build without -Pios never sees the module, and scripts/ci/affected.sh, which reads the line above, gives it to the ios job
if (providers.gradleProperty("ios").isPresent) include(":app:iosApp")
