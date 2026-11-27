plugins {
    id("tyba.kmp.library")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.aboutlibraries)
}

composeCompiler {
    stabilityConfigurationFiles.add(layout.projectDirectory.file("compose-stability.conf"))
}

kotlin {
    android {
        androidResources { enable = true }
    }
    sourceSets {
        all {
            languageSettings.optIn("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
            // why: ADR 0046, the V2 window size classes, the pane scaffolds' navigators and pane expansion are still experimental
            languageSettings.optIn("androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi")
        }
        commonMain.dependencies {
            api(projects.sharedLogic)
            implementation(libs.compose.runtime)
            // why: :androidApp and :desktopApp draw the video surface with Box/Modifier helpers and have no Compose foundation of their own.
            api(libs.compose.foundation)
            implementation(libs.material3)
            implementation(libs.material3.navigation.suite)
            implementation(libs.adaptive)
            implementation(libs.adaptive.layout)
            implementation(libs.adaptive.navigation)
            implementation(libs.materialkolor)
            implementation(libs.compose.components.resources)
            // why: @Preview in commonMain, rendered by the IDE from the jvm target
            implementation(libs.compose.ui.tooling.preview)
            implementation(libs.navigation.compose)
            implementation(libs.material.icons.core)
            implementation(libs.material.icons.extended)
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.room.runtime)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.zoomimage.compose.coil3)
            implementation(libs.compose.ui.backhandler)
            implementation(libs.navigationevent.compose)
            implementation(libs.aboutlibraries.compose.m3)
            // why: ADR 0030, draws the pairing QR code; only its encoder is used
            implementation(libs.zxing.core)
        }
        jvmTest.dependencies {
            // why: TEMPORARY (#269) dumps suspended coroutines when the hang shows
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-debug:1.11.0")
            implementation(projects.testing)
            // why: Compose semantics tests of the shared UI (TestHost) run on the JVM with an in-memory Room library
            implementation(libs.kotlin.test)
            implementation(libs.compose.ui.test)
            implementation(compose.desktop.currentOs)
            implementation(libs.coroutines.test)
            // why: MihonImportScreenTest serves a repo index from a MockEngine
            implementation(libs.ktor.client.mock)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
        }
    }
}

// why: zoomimage brings coroutines-swing, which makes Swing the Main of every :sharedUI test and breaks the navigation tests' teardown; the desktop App brings its own
configurations.matching { it.name.startsWith("jvmTest") }.configureEach { exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-swing") }

compose.resources {
    packageOfResClass = "io.gitlab.marcosfariasdev.tyba.sharedui.resources"
}

// Settings > About reads these from composeResources/files (gitignored, rebuilt on every build).
val aboutDir = layout.projectDirectory.dir("src/commonMain/composeResources/files/about")

aboutLibraries {
    export {
        outputFile = aboutDir.file("libraries.json")
        excludeFields.addAll("developers", "funding")
    }
}

val changelog = providers.exec { commandLine("sh", rootProject.file("scripts/changelog.sh").path) }.standardOutput.asText

val aboutFiles = tasks.register("aboutFiles") {
    val version = project.version.toString()
    val license = rootProject.file("LICENSE")
    val out = aboutDir.asFile
    // why: the configuration cache cannot store a reference to the build script, so the task keeps its own copy of the provider
    val changelog = changelog
    inputs.property("version", version)
    inputs.property("changelog", changelog)
    inputs.file(license)
    outputs.files(listOf("CHANGELOG.md", "LICENSE", "version.txt").map(out::resolve))
    doLast {
        out.mkdirs()
        out.resolve("CHANGELOG.md").writeText(changelog.get())
        license.copyTo(out.resolve("LICENSE"), overwrite = true)
        out.resolve("version.txt").writeText(version)
    }
}

// why: every Compose resources task reads the whole composeResources dir, so each must run after the two that write into it
tasks.matching { it.name != "aboutFiles" && it.name != "exportLibraryDefinitions" && ("Resource" in it.name || "ResClass" in it.name) }
    .configureEach { dependsOn(aboutFiles, "exportLibraryDefinitions") }

// why: TEMPORARY (#269) the CI log has to carry the hang's diagnostics; removed with the fix
tasks.withType<Test>().configureEach {
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
