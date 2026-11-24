plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.aboutlibraries) apply false
}

// why: the one app version (Settings > About, Android versionName, desktop packages) is the release tag `mstack release` makes
val appVersion = providers.exec { commandLine("sh", file("scripts/version.sh").path) }.standardOutput.asText.get().trim()
allprojects { version = appVersion }

subprojects {
    plugins.withId("org.jetbrains.kotlin.multiplatform") {
        tasks.withType<AbstractTestTask>().configureEach {
            // why: allTests makes multiplatform test tasks succeed with failing tests and fails itself instead, so a cached test task would replay those failures as a pass
            outputs.doNotCacheIf("multiplatform test tasks succeed with failing tests") { true }
        }
    }
}
