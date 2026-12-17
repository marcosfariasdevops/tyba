plugins {
    id("tyba.kmp.library")
    id("tyba.kover")
    id("tyba.compose")
    alias(libs.plugins.kotlin.serialization)
}

// why: #1016, what every UI feature shares (the core and itemdialogs packages, their strings and the flags), split from :sharedUI so an
// edit in one feature module recompiles that module alone (docs/build-performance.md)
kotlin {
    android {
        androidResources { enable = true }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.sharedLogic)
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.material3)
            api(libs.material3.navigation.suite)
            api(libs.adaptive)
            api(libs.adaptive.layout)
            api(libs.adaptive.navigation)
            implementation(libs.materialkolor)
            api(libs.compose.components.resources)
            implementation(libs.compose.ui.tooling.preview)
            api(libs.navigation3.ui)
            api(libs.material.icons.core)
            api(libs.material.icons.extended)
            api(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            api(libs.navigationevent.compose)
            api(libs.koin.compose)
            api(libs.lifecycle.viewmodel.compose)
            api(libs.lifecycle.runtime.compose)
            api(libs.lifecycle.viewmodel.savedstate)
            api(libs.savedstate)
            api(libs.koin.compose.viewmodel)
            api(libs.lifecycle.viewmodel.navigation3)
        }
        androidMain.dependencies {
            implementation(libs.coil.gif)
        }
        jvmMain.dependencies {
            implementation(libs.avif)
            implementation(libs.jxlatte)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.uicore.resources"
    nameOfResClass = "CoreRes"
}
