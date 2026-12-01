pluginManagement {
    includeBuild("build-logic")
    repositories { gradlePluginPortal(); mavenCentral(); google() }
}
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
        // why: ADR 0141, jxlatte is published only there; nothing else may resolve from it
        maven("https://jitpack.io") { content { includeModule("com.github.Traneptora", "jxlatte") } }
    }
}
rootProject.name = "tyba"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
include(":extension-api", ":sharedLogic", ":testing", ":sharedUI", ":androidApp", ":desktopApp", ":harness", ":baselineprofile")
