plugins {
    id("tyba.ui.library")
}

// why: #1016, the comic and book readers (the reader and book packages, their strings and the reading fonts), split from :app:sharedUI so an edit
// in a reader recompiles this module alone (docs/build-performance.md); it builds only on :app:ui-core, never on another feature or the shell
kotlin {
    skiaSourceSet()
    sourceSets {
        commonMain.dependencies {
            implementation(projects.app.uiCore)
            implementation(libs.bundles.ui.compose)
            implementation(libs.bundles.ui.lifecycle)
            implementation(libs.bundles.ui.koin)
            // why: paneSizeClass returns WindowSizeClass and LocalShell.window is WindowAdaptiveInfo, from the adaptive and window-core artifacts
            implementation(libs.adaptive)
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.zoomimage.compose.coil3)
            implementation(libs.kotlinx.collections.immutable)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.featurereader.resources"
    nameOfResClass = "ReaderRes"
}
