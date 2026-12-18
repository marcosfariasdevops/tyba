import org.gradle.api.attributes.Usage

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
            implementation(libs.compose.runtime)
            // why: as in sharedUI, only sharedLogic and Compose foundation reach the consumers; the rest stays each module's own dependency
            api(libs.compose.foundation)
            implementation(libs.material3)
            implementation(libs.material3.navigation.suite)
            implementation(libs.adaptive)
            implementation(libs.adaptive.layout)
            implementation(libs.adaptive.navigation)
            implementation(libs.materialkolor)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.navigation3.ui)
            implementation(libs.material.icons.core)
            implementation(libs.material.icons.extended)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.navigationevent.compose)
            implementation(libs.koin.compose)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
            implementation(libs.savedstate)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.lifecycle.viewmodel.navigation3)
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
