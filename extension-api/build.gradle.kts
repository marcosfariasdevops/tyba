plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvmToolchain(21)
    jvm()
    android {
        namespace = "io.gitlab.marcosfariasdev.tyba.extensionapi"
        compileSdk = 37
        minSdk = 26
    }
    sourceSets {
        commonMain.dependencies { api(libs.serialization.json) }
    }
}
