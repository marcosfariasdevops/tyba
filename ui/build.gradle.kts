plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    jvmToolchain(21)
    jvm()
    android {
        namespace = "io.gitlab.marcosfariasdev.tyba.ui"
        compileSdk = 37
        minSdk = 26
        androidResources { enable = true }
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.material3AdaptiveNavigationSuite)
            implementation(compose.components.resources)
            implementation(libs.navigation.compose)
            implementation(libs.material.icons.core)
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.room.runtime)
        }
    }
}

compose.resources {
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.ui.resources"
}
