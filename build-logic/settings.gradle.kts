dependencyResolutionManagement {
    // why: every repository is declared here, so the convention plugins add none that skips the content filters
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // why: Google serves only the Android, Google and AndroidX groups, so no other group can resolve from it. Keep this block equal to
        // the google() block in ../settings.gradle.kts (docs/build-performance.md); nothing checks it.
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
    versionCatalogs { create("libs") { from(files("../gradle/libs.versions.toml")) } }
}
rootProject.name = "build-logic"
include(":convention")
