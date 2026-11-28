plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.aboutlibraries) apply false
    alias(libs.plugins.kover)
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.detekt) apply false
}

// why: the one app version (Settings > About, Android versionName, desktop packages) is the release tag `mstack release` makes
val appVersion = providers.exec { commandLine("sh", file("scripts/version.sh").path) }.standardOutput.asText.get().trim()
allprojects { version = appVersion }

// why: one root report (build/reports/kover/report.xml) is the [[coverage]] report mstack reads; androidApp has no JVM tests to measure
val measured = listOf(":extension-api", ":sharedLogic", ":testing", ":sharedUI", ":desktopApp", ":harness")
dependencies { measured.forEach { kover(project(it)) } }

val ktlintRules = mapOf(
    "ktlint_code_style" to "intellij_idea",
    "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
)

subprojects {
    apply(plugin = "com.diffplug.spotless")
    extensions.configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        kotlin {
            target("src/**/*.kt")
            ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules)
        }
        kotlinGradle { ktlint(libs.versions.ktlint.get()).editorConfigOverride(ktlintRules) }
    }
    if (path in measured) {
        apply(plugin = "org.jetbrains.kotlinx.kover")
        // why: shots and journey render the real App (screenshots, verify-tyba) and need -P inputs, so they are no unit tests to measure
        extensions.configure<kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension> {
            currentProject { instrumentation { disabledForTestTasks.addAll("shots", "journey") } }
        }
    }
}
