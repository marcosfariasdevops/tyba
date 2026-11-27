pluginManagement {
    includeBuild("build-logic")
    repositories { gradlePluginPortal(); mavenCentral(); google() }
}
dependencyResolutionManagement {
    repositories { mavenCentral(); google() }
}
rootProject.name = "tyba"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
include(":extension-api", ":sharedLogic", ":testing", ":sharedUI", ":androidApp", ":desktopApp", ":harness", ":baselineprofile")
