import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.attributes.Usage

plugins {
    id("tyba.kmp.library")
    id("tyba.kover")
    id("tyba.compose")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.aboutlibraries)
}

// why: sharedUI's Android host test also reads the strings of ui-core and feature-reader; their consumable configurations expose each module's
// asset copy without reaching into that module's tasks
val moduleComposeResourcesForHostTests = configurations.create("moduleComposeResourcesForHostTests") {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage::class.java, "tyba-compose-resources"))
    }
}
dependencies {
    add(moduleComposeResourcesForHostTests.name, projects.uiCore)
    add(moduleComposeResourcesForHostTests.name, projects.featureReader)
}

kotlin {
    // why: Robolectric reads the merged manifest (ui-test-manifest's ComponentActivity, which runComposeUiTest launches), resources and assets
    enableAndroidHostTest(includeAndroidResources = true)
    // why: UiTest, the base class of a screen test, is an expect class whose Android host actual carries Robolectric's runner, and expect/actual classes are still Beta
    targets.configureEach { compilations.matching { "test" in it.name.lowercase() }.configureEach { compileTaskProvider.configure { compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes") } } }
    android {
        androidResources { enable = true }
    }
    sourceSets {
        commonMain.dependencies {
            api(projects.sharedLogic)
            // why: #1016, the shared UI the features and the apps build on (PlayerUi, PlayerPlatform, BookReadAloud reach the apps through it)
            api(projects.uiCore)
            // why: #1016, the comic and book readers App draws as overlays
            implementation(projects.featureReader)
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
            implementation(libs.navigation3.ui)
            implementation(libs.material.icons.core)
            implementation(libs.material.icons.extended)
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.room.runtime)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.navigationevent.compose)
            implementation(libs.aboutlibraries.compose.m3)
            // why: docs/sync.md, draws the pairing QR code; only its encoder is used
            implementation(libs.zxing.core)
            // why: #725, App resolves the graph the entry points start with koinInject (ADR 0002)
            implementation(libs.koin.compose)
            // why: #952, a ViewModel per destination with its SavedStateHandle, declared with viewModelOf and taken with koinViewModel (docs/ui.md)
            implementation(libs.lifecycle.viewmodel.compose)
            // why: #1010, collectAsStateWithLifecycle stops collecting a ViewModel's flow while the screen is in the background
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
            implementation(libs.savedstate)
            implementation(libs.koin.compose.viewmodel)
            // why: #1011, a ViewModel and its SavedStateHandle per back stack entry of NavDisplay (docs/ui.md)
            implementation(libs.lifecycle.viewmodel.navigation3)
        }
        androidMain.dependencies {
            implementation(libs.coil.gif)
        }
        jvmMain.dependencies {
            implementation(libs.avif)
            implementation(libs.jxlatte)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.compose.ui.test)
            implementation(libs.coroutines.test)
            // why: the screen tests (TestHost) build the app's graph from the fakes and the in-memory Room library of :testing, on the JVM and on the Android host
            implementation(projects.testing)
            // why: MihonImportScreenTest serves a repo index from a MockEngine
            implementation(libs.ktor.client.mock)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
        }
        // why: the Android docs run Compose UI host tests on Robolectric, whose runner is JUnit 4; kotlin.test binds to JUnit 4 through :testing
        matching { it.name == "androidHostTest" }.configureEach {
            dependencies {
                implementation(libs.robolectric)
                implementation(libs.junit4)
                implementation(libs.compose.ui.test.manifest)
            }
        }
        jvmTest.dependencies {
            // why: the reader tests that stay here (AnimatedPageRequestsTest, PagePreloadLayoutTest) drive zoomimage, which :feature-reader keeps to itself
            implementation(libs.zoomimage.compose.coil3)
            implementation(libs.roborazzi.compose.desktop)
            implementation(libs.roborazzi.core)
            implementation(compose.desktop.currentOs)
            // why: #725, KoinModulesTest checks that every module resolves
            implementation(libs.koin.test)
        }
    }
}

// why: the Compose plugin wires the resources of the Android target only as assets (the variant and its device test), never onto the host test
// classpath, while the host run reads them with the JVM resources library from the classpath. The plugin's own asset copy of the Android main
// variant already holds them under composeResources/<package>/, the layout that reader expects
kotlin.sourceSets.matching { it.name == "androidHostTest" }.configureEach {
    // why: the plugin registers the copy task (an internal class) once the Android variant exists, so it is matched lazily by name; the device test has a copy of its own
    resources.srcDir(tasks.named { it.startsWith("copy") && it.endsWith("ComposeResourcesToAndroidAssets") && "Test" !in it })
    // why: the strings and fonts of ui-core and feature-reader live in the same layout; the resolvable configuration carries their asset copies and
    // build dependencies across projects
    resources.srcDir(moduleComposeResourcesForHostTests.incoming.files)
}

// why: testDatabase() (:testing) opens an in-memory Room without a Context and the bundled SQLite of the host, which only the JVM variants
// offer; Compose, Material and the rest of the UI run their Android variants on Robolectric
androidHostTestOnJvmVariants(
    libraries = setOf(
        libs.room.runtime.get().module.toString(),
        "androidx.sqlite:sqlite",
        libs.sqlite.bundled.get().module.toString(),
        libs.quickjs.get().module.toString(),
    ),
)

extensions.configure<KoverProjectExtension> {
    // why: the coverage floor uses the JVM run of commonTest; the Android host runs the same suite as a separate verification
    currentProject { instrumentation { disabledForTestTasks.add("testAndroidHostTest") } }
}

// why: zoomimage brings coroutines-swing, which makes Swing the Main of every :sharedUI test and breaks the navigation tests' teardown; the desktop App brings its own
configurations.matching { it.name.startsWith("jvmTest") }.configureEach { exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-swing") }

// why: ADR 0015, the screen goldens: ScreenshotTest renders the main destinations per window size class and theme. Kept out of jvmTest so a
// golden run never rides on the other tests' load; `check` runs verifyScreenshots, `recordScreenshots` rewrites the goldens.
tasks.named<Test>("jvmTest") { filter.excludeTestsMatching("*.screenshots.*") }

fun screenshotTask(name: String, mode: String) = tasks.register<Test>(name) {
    group = "verification"
    val compilation = kotlin.targets.getByName("jvm").compilations.getByName("test")
    classpath = files(compilation.output.allOutputs, compilation.runtimeDependencyFiles)
    testClassesDirs = compilation.output.classesDirs
    filter.includeTestsMatching("*.screenshots.*")
    // why: run beside jvmTest, the two test JVMs load the runner enough to expose the UI tests' timing races
    mustRunAfter(tasks.named("jvmTest"))
    val dir = layout.projectDirectory.dir("src/jvmTest/screenshots")
    inputs.dir(dir)
    // why: fixed fonts, zone and locale are what make a golden the same on every machine
    environment("FONTCONFIG_FILE", dir.file("fonts.conf").asFile.path)
    jvmArgs("-Duser.timezone=UTC", "-Duser.language=en", "-Duser.country=US", "-Dfile.encoding=UTF-8")
    systemProperty("roborazzi.test.$mode", "true")
    systemProperty("screenshots.dir", dir.dir("golden").asFile.path)
    systemProperty("roborazzi.output.dir", layout.buildDirectory.dir("screenshots").get().asFile.path)
    testLogging.showStandardStreams = false
}
val recordScreenshots = screenshotTask("recordScreenshots", "record")
recordScreenshots { outputs.upToDateWhen { false } }
val verifyScreenshots = screenshotTask("verifyScreenshots", "verify")
tasks.named("check") { dependsOn(verifyScreenshots) }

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

// why: only a packaging build (-PappVersion) shows the tags' release notes; any other build shows CHANGELOG.md alone, so a new tag changes
// no input of aboutFiles and of every task that reads sharedUI's resources (#438)
val changelogCommand = listOfNotNull("sh", layout.settingsDirectory.file("scripts/release/changelog.sh").asFile.path, "--no-tags".takeUnless { providers.gradleProperty("appVersion").isPresent })
val releaseNotes = providers.exec { commandLine(changelogCommand) }.standardOutput.asText

val aboutFiles = tasks.register<AboutFiles>("aboutFiles") {
    version.set(project.version.toString())
    changelog.set(releaseNotes)
    license.set(layout.settingsDirectory.file("LICENSE"))
    outputDir.set(aboutDir)
}

// why: every Compose resources task reads the whole composeResources dir, so each must run after the two that write into it
tasks.matching { it.name != "aboutFiles" && it.name != "exportLibraryDefinitions" && ("Resource" in it.name || "ResClass" in it.name) }
    .configureEach { dependsOn(aboutFiles, "exportLibraryDefinitions") }
