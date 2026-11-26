plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    // why: the extension contract is what third-party code compiles against (ADR 0002), so the style the guide only asks for is a build rule here
    explicitApi()
    jvmToolchain(libs.versions.jdk.get().toInt())
    jvm()
    android {
        namespace = "io.gitlab.marcosfariasdev.tyba.extensionapi"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    sourceSets {
        commonMain.dependencies { api(libs.serialization.json) }
    }
}
