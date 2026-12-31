plugins {
    id("tyba.ui.library")
}

// why: the settings screens and their strings, split from
// :app:sharedUI so an edit in them recompiles this module alone (docs/build-performance.md); it builds only on :app:ui-core, never on another feature or the shell
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.app.uiCore)
            implementation(libs.bundles.ui.compose)
            implementation(libs.bundles.ui.lifecycle)
            implementation(libs.bundles.ui.koin)
            // why: ListDetail takes WindowAdaptiveInfo, LocalShell.window and windowMargin use it, and PaneExpansionAnchor comes from adaptive-layout
            implementation(libs.adaptive)
            implementation(libs.adaptive.layout)
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.aboutlibraries.compose.m3)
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
