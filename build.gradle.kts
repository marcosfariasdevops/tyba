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
