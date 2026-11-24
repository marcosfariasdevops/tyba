plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    // why: the extension contract is what third-party code compiles against (ADR 0002), so the style the guide only asks for is a build rule here
    explicitApi()
    jvmToolchain(25)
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
