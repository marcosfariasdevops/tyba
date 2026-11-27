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
}

// why: the one app version (Settings > About, Android versionName, desktop packages) is the release tag `mstack release` makes
val appVersion = providers.exec { commandLine("sh", file("scripts/version.sh").path) }.standardOutput.asText.get().trim()
allprojects { version = appVersion }

// why: one root report (build/reports/kover/report.xml) is the [[coverage]] report mstack reads; androidApp has no JVM tests to measure
val measured = listOf(":extension-api", ":sharedLogic", ":testing", ":sharedUI", ":desktopApp", ":harness")
dependencies { measured.forEach { kover(project(it)) } }

// why: the rules today's code breaks and spotlessApply cannot fix stay off, so touching a file never fails on code it did not change
val ktlintRules = mapOf(
    "ktlint_code_style" to "intellij_idea",
    "max_line_length" to "off",
    "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
) + listOf(
    "trailing-comma-on-call-site", "trailing-comma-on-declaration-site", "multiline-expression-wrapping", "function-signature",
    "class-signature", "chain-method-continuation", "no-wildcard-imports", "filename", "backing-property-naming", "property-naming",
    "function-naming", "kdoc", "mixed-condition-operators",
).associate { "ktlint_standard_$it" to "disabled" }

subprojects {
    apply(plugin = "com.diffplug.spotless")
    extensions.configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        // why: the code predates the formatter, so only files a change touches against dev must be formatted (the mstack jvm-format check)
        ratchetFrom("origin/dev")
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
    plugins.withId("org.jetbrains.kotlin.multiplatform") {
        tasks.withType<AbstractTestTask>().configureEach {
            // why: allTests makes multiplatform test tasks succeed with failing tests and fails itself instead, so a cached test task would replay those failures as a pass
            outputs.doNotCacheIf("multiplatform test tasks succeed with failing tests") { true }
        }
    }
}
