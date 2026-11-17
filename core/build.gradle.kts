plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvmToolchain(21)
    jvm()
    android {
        namespace = "io.gitlab.marcosfariasdev.tyba.core"
        compileSdk = 37
        minSdk = 26
    }
    sourceSets {
        commonMain.dependencies { api(project(":extension-api")) }
        commonTest.dependencies { implementation(libs.kotlin.test) }
    }
}
