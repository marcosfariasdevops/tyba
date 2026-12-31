plugins {
    id("tyba.ui.library")
}

// why: the subscriptions and media link screens (the subscriptions and medialink packages, which use each other, and their strings), split from
// :app:sharedUI so an edit in them recompiles this module alone (docs/build-performance.md); it builds only on :app:ui-core, never on another feature or the shell
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.app.uiCore)
            implementation(libs.bundles.ui.compose)
            implementation(libs.bundles.ui.lifecycle)
            implementation(libs.bundles.ui.koin)
            // why: paneSizeClass returns WindowSizeClass and LocalShell.window is WindowAdaptiveInfo, from the adaptive and window-core artifacts
            implementation(libs.adaptive)
            implementation(libs.coil.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources"
    nameOfResClass = "SubscriptionsRes"
}
