plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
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
        all { languageSettings.optIn("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi") }
        commonMain.dependencies {
            api(project(":core"))
            implementation(compose.runtime)
            // why: :android and :desktop draw the video surface with Box/Modifier helpers and have no Compose foundation of their own.
            api(compose.foundation)
            implementation(libs.material3)
            implementation(compose.components.resources)
            implementation(libs.navigation.compose)
            implementation(libs.material.icons.core)
            implementation(libs.material.icons.extended)
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.room.runtime)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.compose.ui.backhandler)
        }
    }
}

compose.resources {
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.ui.resources"
}
