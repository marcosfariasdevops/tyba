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
