pluginManagement {
    includeBuild("build-logic")
    repositories { gradlePluginPortal(); mavenCentral(); google() }
}
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
        // why: docs/reader.md, jxlatte is published only there; nothing else may resolve from it
        maven("https://jitpack.io") { content { includeModule("com.github.Traneptora", "jxlatte") } }
    }
}
rootProject.name = "tyba"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
include(":extension-api", ":sharedLogic", ":testing", ":architecture", ":sharedUI", ":androidApp", ":desktopApp", ":harness", ":baselineprofile")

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
