import org.gradle.api.attributes.Usage

plugins {
    id("tyba.kmp.library")
    id("tyba.kover")
    id("tyba.compose")
    alias(libs.plugins.kotlin.serialization)
}

// why: #1016, the comic and book readers (the reader and book packages, their strings and the reading fonts), split from :sharedUI so an edit
// in a reader recompiles this module alone (docs/build-performance.md); it builds only on :ui-core, never on another feature or the shell
kotlin {
    android {
        androidResources { enable = true }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(projects.uiCore)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.material3)
            implementation(libs.adaptive)
            implementation(libs.adaptive.layout)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.material.icons.core)
            implementation(libs.material.icons.extended)
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.zoomimage.compose.coil3)
            implementation(libs.navigationevent.compose)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
            implementation(libs.savedstate)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.featurereader.resources"
    nameOfResClass = "ReaderRes"
}

// why: sharedUI's Android host test reads Compose resources from the classpath, and Isolated Projects keeps it from naming this module's copy task.
// A consumable configuration hands out a copy of this module's Android main asset copy, which holds the strings under composeResources/<package>/;
// the plugin registers its copy task (an internal class) once the Android variant exists, so it is matched lazily by name
val hostTestComposeResources = tasks.register<Sync>("hostTestComposeResources") {
    from(tasks.named { it.startsWith("copy") && it.endsWith("ComposeResourcesToAndroidAssets") && "Test" !in it })
    into(layout.buildDirectory.dir("hostTestComposeResources"))
}
configurations.consumable("composeResourcesForHostTests") {
    attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage::class.java, "tyba-compose-resources")) }
    outgoing.artifact(hostTestComposeResources)
}
