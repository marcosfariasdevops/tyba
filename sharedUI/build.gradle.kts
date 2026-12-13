import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.attributes.java.TargetJvmEnvironment
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

plugins {
    id("tyba.kmp.library")
    id("tyba.kover")
    id("tyba.compose")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.aboutlibraries)
}

kotlin {
    enableAndroidHostTest()
    android {
        androidResources { enable = true }
    }
    sourceSets {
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
            implementation(libs.navigationevent.compose)
            implementation(libs.aboutlibraries.compose.m3)
            // why: docs/sync.md, draws the pairing QR code; only its encoder is used
            implementation(libs.zxing.core)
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
        }
        matching { it.name == "androidHostTest" }.configureEach {
            dependencies {
                implementation(libs.kotlin.test.junit5)
                implementation(libs.junit.jupiter)
                runtimeOnly(libs.junit.platform.launcher)
                implementation(compose.desktop.currentOs)
            }
        }
        jvmTest.dependencies {
            // why: Compose semantics tests of the shared UI (TestHost) run on the JVM with an in-memory Room library
            implementation(projects.testing)
            implementation(libs.roborazzi.compose.desktop)
            implementation(libs.roborazzi.core)
            implementation(compose.desktop.currentOs)
            // why: MihonImportScreenTest serves a repo index from a MockEngine
            implementation(libs.ktor.client.mock)
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
        }
    }
}

extensions.configure<KotlinMultiplatformAndroidComponentsExtension> {
    val hostJvm = objects.named<TargetJvmEnvironment>(TargetJvmEnvironment.STANDARD_JVM)
    val hostLibraries = setOf(
        libs.room.runtime.get().module.toString(),
        "androidx.sqlite:sqlite",
        libs.sqlite.bundled.get().module.toString(),
        libs.quickjs.get().module.toString(),
    )
    // why: Compose UI tests and the Roborazzi desktop capture need a UI host; on the Android host they run the JVM (Skiko) variants of Compose, as the sharedUI jvmTest does
    val hostGroups = listOf("org.jetbrains.compose.", "org.jetbrains.androidx.", "androidx.compose.", "org.jetbrains.skiko", "io.coil-kt.coil3", "io.github.takahirom.roborazzi")
    onVariants { variant ->
        variant.hostTests.values.forEach { hostTest ->
            listOf(hostTest.compileConfiguration, hostTest.runtimeConfiguration).forEach { configuration ->
                configuration.resolutionStrategy.dependencySubstitution {
                    all {
                        val dependency = requested as? ModuleComponentSelector
                        if (dependency != null && (dependency.moduleIdentifier.toString() in hostLibraries || hostGroups.any { dependency.group.startsWith(it) })) {
                            // why: use the JVM variant of a library whose Android variant needs a device or Robolectric
                            useTarget(
                                variant(dependency) {
                                    attributes {
                                        attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, hostJvm)
                                        attribute(KotlinPlatformType.attribute, KotlinPlatformType.jvm)
                                    }
                                },
                            )
                        }
                    }
                }
            }
            // why: same as jvmTest, zoomimage's coroutines-swing would make Swing the Main of every test
            listOf(hostTest.compileConfiguration, hostTest.runtimeConfiguration).forEach { it.exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-swing") }
            hostTest.configureTestTask { testTask -> testTask.useJUnitPlatform() }
        }
    }
}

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
val changelog = providers.exec { commandLine(changelogCommand) }.standardOutput.asText

val aboutFiles = tasks.register("aboutFiles") {
    val version = project.version.toString()
    val license = layout.settingsDirectory.file("LICENSE").asFile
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
