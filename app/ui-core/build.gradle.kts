plugins {
    id("tyba.ui.library")
    alias(libs.plugins.kotlin.serialization)
}

// why: #1016, what every UI feature shares (the core and itemdialogs packages, their strings and the flags), split from :app:sharedUI so an
// edit in one feature module recompiles that module alone (docs/build-performance.md)
kotlin {
    skiaSourceSet()
    sourceSets {
        commonMain.dependencies {
            api(projects.core.sharedLogic)
            // why: as in sharedUI, only sharedLogic and Compose foundation reach the consumers; the rest stays each module's own dependency
            api(libs.compose.foundation)
            // why: the routes in core are NavKeys, and navigation3-ui exposes navigation3-runtime, so consumers do not re-declare it
            api(libs.navigation3.ui)
            implementation(libs.bundles.ui.compose)
            implementation(libs.bundles.ui.lifecycle)
            implementation(libs.bundles.ui.koin)
            implementation(libs.material3.navigation.suite)
            implementation(libs.adaptive)
            implementation(libs.adaptive.layout)
            implementation(libs.adaptive.navigation)
            implementation(libs.materialkolor)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.coil.compose)
            // why: CoverViewer picks an own cover image for a series or a volume
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.navigationevent.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
            implementation(libs.savedstate)
            implementation(libs.lifecycle.viewmodel.navigation3)
        }
        getByName("jvmSharedMain").dependencies {
            // why: QrCode draws the pairing and watch together QR codes; only its encoder is used
            implementation(libs.zxing.core)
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
