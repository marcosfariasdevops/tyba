pluginManagement {
    includeBuild("build-logic")
    repositories {
        // why: Gradle's repository content filtering, Google serves only the Android, Google and AndroidX groups, so no other group resolves from it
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
include(":extension-api", ":sharedLogic", ":testing", ":sharedUI", ":androidApp", ":desktopApp", ":harness", ":baselineprofile")

// why: ADR 0018, plugins and test libraries bring versions with known vulnerabilities; every configuration of every project, the
// plugin classpath included, resolves at least the version gradle/dependency-floors.txt names
run {
    val floors = file("gradle/dependency-floors.txt").readLines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }
        .associate { line -> line.substringBeforeLast(':') to line.substringAfterLast(':') }
    val raiseToFloor = Action<Configuration> {
        resolutionStrategy.eachDependency {
            val floor = floors["${requested.group}:${requested.name}"] ?: return@eachDependency
            val version = requested.version?.takeIf { it.firstOrNull()?.isDigit() == true } ?: return@eachDependency
            fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val (have, need) = parts(version) to parts(floor)
            val order = (0 until maxOf(have.size, need.size)).map { have.getOrElse(it) { 0 } - need.getOrElse(it) { 0 } }.firstOrNull { it != 0 }
            if (order != null && order < 0) {
                useVersion(floor)
                because("ADR 0018: gradle/dependency-floors.txt")
            }
        }
    }
    gradle.lifecycle.beforeProject {
        buildscript.configurations.configureEach(raiseToFloor)
        configurations.configureEach(raiseToFloor)
    }
}
