plugins {
    id("tyba.ui.library")
}

// why: the settings screens and their strings, split from
// :sharedUI so an edit in them recompiles this module alone (docs/build-performance.md); it builds only on :ui-core, never on another feature or the shell
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.uiCore)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.material3)
            implementation(libs.adaptive)
            implementation(libs.adaptive.layout)
            implementation(libs.adaptive.navigation)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.material.icons.core)
            implementation(libs.material.icons.extended)
            implementation(libs.coil.compose)
            implementation(libs.filekit.dialogs.compose)
            // why: SettingsModule passes an HttpClient to TunnelProviders
            implementation(libs.ktor.client.core)
            implementation(libs.aboutlibraries.compose.m3)
            implementation(libs.navigationevent.compose)
            // why: the ui-core routes these screens push are NavKeys
            implementation(libs.navigation3.ui)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
            implementation(libs.savedstate)
        }
        getByName("jvmSharedMain").dependencies {
            // why: QrImage decodes QR codes from the network settings' pictures; only its decoder is used
            implementation(libs.zxing.core)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.featuresettings.resources"
    nameOfResClass = "SettingsRes"
}
