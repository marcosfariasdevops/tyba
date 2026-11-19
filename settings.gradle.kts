pluginManagement {
    repositories { gradlePluginPortal(); mavenCentral(); google() }
}
dependencyResolutionManagement {
    repositories { mavenCentral(); google() }
}
rootProject.name = "tyba"
include(":extension-api", ":core", ":testing", ":ui", ":android", ":desktop", ":harness")
