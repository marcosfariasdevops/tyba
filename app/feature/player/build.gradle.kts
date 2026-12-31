plugins {
    id("tyba.ui.library")
}

// why: the player and watch together screens (the player and watch packages, their strings), split from :app:sharedUI so an edit in the player
// recompiles this module alone (docs/build-performance.md); it builds only on :app:ui-core, never on another feature or the shell
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.app.uiCore)
            implementation(libs.bundles.ui.compose)
            implementation(libs.bundles.ui.lifecycle)
            implementation(libs.bundles.ui.koin)
            implementation(libs.adaptive)
            implementation(libs.adaptive.layout)
            implementation(libs.adaptive.navigation)
            implementation(libs.coil.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.featureplayer.resources"
    nameOfResClass = "PlayerRes"
}
