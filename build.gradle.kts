// why: ADR 0018, the plugins below bring versions with advisories onto the build script classpath (the Android Gradle Plugin, Android lint,
// Kover's reporter), which the convention plugins' floors do not reach; the same file raises them here, each line's comment as its reason
buildscript {
    // why: the buildscript block cannot call build-logic, so this is a copy of parseDependencyFloors in
    // build-logic/convention/src/main/kotlin/DependencyFloors.kt; DependencyFloorsParityTest (build-logic) runs the lines from `var reason`
    // to the closing of `floors` below and fails when they read a file differently from it, so keep that span as it is
    var reason = ""
    val floors = file("gradle/dependency-floors.txt").readLines().map(String::trim).filter(String::isNotEmpty).mapNotNull { line ->
        if (line.startsWith("#")) null.also { reason = line.removePrefix("#").trim() } else line to reason
    }
    dependencies {
        constraints { floors.forEach { (floor, why) -> classpath(floor) { because("ADR 0018: $why") } } }
    }
}

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.compose.hot.reload) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.aboutlibraries) apply false
    alias(libs.plugins.kover)
    id("tyba.coverage.ratchet")
    id("tyba.spotless")
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.detekt) apply false
}

// why: one root report (build/reports/kover/report.xml) is the report coverageRatchet reads; androidApp is not measured, so its
// unit tests (Robolectric included) add no coverage and the Android app stays outside the ratchet (docs/testing.md).
// Each of these modules applies tyba.kover; :architecture has no main code to measure
val measured = listOf(":extension-api", ":core:sharedLogic", ":testing", ":app:sharedUI", ":app:desktopApp", ":harness")
// why: ui-core and the feature modules keep the sharedui package names, so their classes count under the sharedUI floor; the report measures them without giving them a floor yet. desktop-webview keeps the desktop package name and counts under the desktopApp floor
val reported = listOf(":extension-api", ":core:sharedLogic", ":testing", ":app:ui-core", ":app:feature:reader", ":app:feature:player", ":app:feature:subscriptions", ":app:feature:settings", ":app:sharedUI", ":app:desktop-webview", ":app:desktopApp", ":harness")
dependencies { reported.forEach { kover(project(it)) } }

kover {
    reports {
        filters {
            excludes {
                // why: generated code (Compose resources, Room's DAO, migration and database implementations) has no test to write (ADR 0015)
                packages("io.gitlab.marcosfariasdev.tyba.sharedui.resources", "io.gitlab.marcosfariasdev.tyba.uicore.resources", "io.gitlab.marcosfariasdev.tyba.featurereader.resources", "io.gitlab.marcosfariasdev.tyba.featureplayer.resources", "io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources", "io.gitlab.marcosfariasdev.tyba.featuresettings.resources", "tyba.app.desktopapp.generated.resources")
                classes("*_Impl", "*_Impl$*", "*DatabaseConstructor", "*DatabaseConstructor$*")
            }
        }
    }
}

tasks.named<CoverageRatchet>("coverageRatchet") { modules.set(measured.map { it.substringAfterLast(":") }) }

// why: gradle/gradle-daemon-jvm.properties picks the JVM the daemon starts on; it is written by this task, so the version comes from the
// same catalog entry as the toolchain
tasks.updateDaemonJvm { languageVersion = JavaLanguageVersion.of(libs.versions.jdk.get()) }
