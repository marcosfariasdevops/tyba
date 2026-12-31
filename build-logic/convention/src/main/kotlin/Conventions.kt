import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CompileSdkSpec
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.dsl.Lint
import com.android.build.api.dsl.TestExtension
import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.attributes.java.TargetJvmEnvironment
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.testing.AbstractTestTask
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register
import org.gradle.kotlin.dsl.withType
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

private fun Project.catalogVersion(name: String): Int = catalogString(name).toInt()

private fun Project.catalogString(name: String): String = extensions.getByType<VersionCatalogsExtension>().named("libs").findVersion(name).get().requiredVersion

/** The catalog's compile SDK, written `<major>.<minor>`: a minor release of Android has APIs of its own. */
private fun CompileSdkSpec.catalogRelease(project: Project) {
    val (major, minor) = project.catalogString("android-compileSdk").split('.').map(String::toInt)
    version = release(major) { minorApiLevel = minor }
}

/** Sets the module's version to the app version. */
private fun Project.appVersion() {
    // why: the app version (Settings > About, Android versionName, desktop packages) is the release tag only in packaging builds, which pass
    // -PappVersion=$(sh scripts/release/version.sh) (scripts/package/*.sh, release.yml); every other build is 0.0.0-dev, so a new tag
    // changes no input of the tests, lint and detekt (#438)
    version = providers.gradleProperty("appVersion").getOrElse("0.0.0-dev")
}

private fun Project.kotlinToolchain() {
    pluginManager.apply("tyba.detekt")
    pluginManager.apply("tyba.spotless")
    extensions.configure<KotlinProjectExtension>("kotlin") { jvmToolchain(catalogVersion("jdk")) }
    // why: a new compiler warning fails the build (#291); every main, test and Android compilation of the module goes through a compilation task
    tasks.withType<KotlinCompilationTask<*>>().configureEach { compilerOptions.allWarningsAsErrors.set(true) }
    // why: every test JVM unpacks the SQLite and QuickJS native libraries into java.io.tmpdir and never deletes them; on a host
    // whose /tmp is RAM (tmpfs) 4 GB of copies piled up and OOM-killed the CI job (#350),
    // so they go to the task's dir under build/; the tests leave their files behind, so each run first empties what the last one left (#413)
    tasks.withType<Test>().configureEach {
        val tmp = layout.buildDirectory.dir("tmp/$name")
        // why: the argument provider reads the build directory lazily, once the task executes
        jvmArgumentProviders.add(
            CommandLineArgumentProvider {
                listOf("-Djava.io.tmpdir=${tmp.get().asFile.absolutePath}")
            },
        )
        doFirst {
            tmp.get().asFile.apply { mkdirs() }.listFiles()?.forEach { it.deleteRecursively() }
        }
    }
    // why: the short format names only the exception and the test's first line, which a helper shares between many waits; the message
    // and the stack say which wait timed out, and a flaky failure on a runner is often the only evidence there is (#566)
    tasks.withType<AbstractTestTask>().configureEach { testLogging { exceptionFormat = TestExceptionFormat.FULL } }
}

// why: ADR 0015, no baseline and no rule turned off; a finding fails `check` (#294). One lint.xml holds the ignores for dependency jars
private fun Lint.strictLint(project: Project) {
    warningsAsErrors = true
    abortOnError = true
    lintConfig = project.layout.settingsDirectory.file("config/lint/lint.xml").asFile
}

// why: runTest and TestScope, the test dispatchers and the Flow test helpers are ExperimentalCoroutinesApi; only a module whose tests use them
// opts in, so a module without coroutines tests needs no coroutines-test dependency
private const val TEST_OPT_IN = "kotlinx.coroutines.ExperimentalCoroutinesApi"

/**
 * Opts the module's test source sets in to ExperimentalCoroutinesApi. Call it only in a module whose tests declare kotlinx-coroutines-test: the
 * marker lives in that dependency, so opting in a module without it forces the module to carry a dependency its tests never use.
 */
fun Project.optInExperimentalCoroutinesApiInTests() {
    extensions.configure<KotlinProjectExtension>("kotlin") {
        sourceSets.matching { it.name == "test" || it.name.endsWith("Test") }.configureEach { languageSettings.optIn(TEST_OPT_IN) }
    }
}

/** Kotlin Multiplatform with the jvm() target on the catalog's JDK and, in a build with `-Pios`, the iOS targets. */
class KmpPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.multiplatform")
            kotlinToolchain()
            appVersion()
            dependencyFloors()
            extensions.configure<KotlinMultiplatformExtension> {
                jvm()
                // why: behind -Pios so no other build downloads the Kotlin/Native compiler or its libraries
                // why: the simulator target too, which is what a runner can start and photograph, and the one the tests run on
                if (providers.gradleProperty("ios").isPresent) {
                    iosArm64()
                    iosSimulatorArm64()
                }
            }
            // why: a test on the simulator starts in /, not in the module as on the JVM; simctl hands the test the variable without its prefix
            tasks.withType<KotlinNativeSimulatorTest>().configureEach {
                environment("SIMCTL_CHILD_TYBA_MODULE_DIR", projectDir.absolutePath, tracked = false)
            }
        }
    }
}

/**
 * `io.gitlab.marcosfariasdev.tyba.` and the module's Gradle path without `app` or `core`, in lowercase letters: `:core:sharedLogic` is `sharedlogic` and
 * `:app:feature:player` is `featureplayer`, the names they had before they moved into those folders (#2396).
 */
internal fun Project.basePackage(): String = "io.gitlab.marcosfariasdev.tyba." + path.removePrefix(":app:").removePrefix(":core:").filter(Char::isLetterOrDigit).lowercase()

/** [KmpPlugin] plus the Android library target, namespaced by [basePackage]. */
class KmpLibraryPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            apply<KmpPlugin>()
            pluginManager.apply("com.android.kotlin.multiplatform.library")
            // why: ADR 0002, code the JVM and Android targets share byte for byte sits in jvmSharedMain, and what needs a library with no web
            // artifact in nonWebMain, above it and nativeMain; the rest of the default hierarchy stays
            extensions.configure<KotlinMultiplatformExtension> {
                applyDefaultHierarchyTemplate {
                    common {
                        group("nonWeb") {
                            group("jvmShared") {
                                withJvm()
                                // why: withAndroidTarget matches only the old Android target, not the one of com.android.kotlin.multiplatform.library
                                withCompilations { it.platformType == KotlinPlatformType.androidJvm }
                            }
                            group("native")
                        }
                    }
                }
            }
            // why: the Kotlin Multiplatform Android library plugin registers no lint task of its own; com.android.lint adds lint to check (#348)
            pluginManager.apply("com.android.lint")
            // why: com.android.lint also lints the jvm target, where Room's generated DAOs and the JetBrains AndroidX artifacts read as restricted API; Android Lint is for the Android target (#348)
            tasks.matching { it.name.startsWith("lint") && "Jvm" in it.name }.configureEach { enabled = false }
            extensions.configure<KotlinMultiplatformExtension> {
                targets.withType(KotlinMultiplatformAndroidLibraryTarget::class.java).configureEach {
                    namespace = project.basePackage()
                    compileSdk { catalogRelease(project) }
                    minSdk = catalogVersion("android-minSdk")
                    lint { strictLint(project) }
                }
            }
        }
    }
}

/**
 * Enables the Android library's host compilation of commonTest for an opt-in module. [includeAndroidResources] hands the module's merged
 * manifest, resources and assets to the host tests, which Robolectric reads (the Android plugin's `isIncludeAndroidResources`).
 */
fun KotlinMultiplatformExtension.enableAndroidHostTest(includeAndroidResources: Boolean = false) {
    targets.withType(KotlinMultiplatformAndroidLibraryTarget::class.java).configureEach {
        withHostTest { isIncludeAndroidResources = includeAndroidResources }
    }
    // why: the coverage floor uses the JVM run of commonTest; the Android host runs the same suite as a separate verification
    project.pluginManager.withPlugin("org.jetbrains.kotlinx.kover") {
        project.extensions.configure<KoverProjectExtension> {
            currentProject { instrumentation { disabledForTestTasks.add("testAndroidHostTest") } }
        }
    }
}

/**
 * Runs the module's Android host tests on the JVM variants of [libraries], module coordinates ("group:name") whose Android variant needs a
 * device or a `Context` the tests do not pass.
 */
fun Project.androidHostTestOnJvmVariants(libraries: Set<String>) {
    val hostJvm = objects.named<TargetJvmEnvironment>(TargetJvmEnvironment.STANDARD_JVM)
    extensions.configure<KotlinMultiplatformAndroidComponentsExtension> {
        onVariants { variant ->
            variant.hostTests.values.forEach { hostTest ->
                listOf(hostTest.compileConfiguration, hostTest.runtimeConfiguration).forEach { configuration ->
                    configuration.resolutionStrategy.dependencySubstitution {
                        all {
                            val dependency = requested as? ModuleComponentSelector
                            if (dependency != null && dependency.moduleIdentifier.toString() in libraries) {
                                // why: use the JVM variant (in-memory Room without a Context, the host's JNI libraries, the HTTP client) instead of the Android one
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
            }
        }
    }
}

/**
 * Runs the module's Robolectric tests (the Android host tests of a library, the unit tests of the app) offline, on the Android framework jar
 * Gradle resolves, so it sits in the Gradle cache that CI restores instead of being downloaded into ~/.m2 while a test runs (#1096).
 */
fun Project.robolectricOffline() {
    val scope = configurations.dependencyScope("robolectricAndroidAll")
    val jar = configurations.resolvable("robolectricAndroidAllJar") {
        extendsFrom(scope.get())
        isTransitive = false
    }
    dependencies.add(scope.name, extensions.getByType<VersionCatalogsExtension>().named("libs").findLibrary("robolectric-android-all").get())
    // why: robolectric.dependency.dir takes a directory that holds the jar under its Maven file name
    val sync = tasks.register<Sync>("syncRobolectricAndroidAll") {
        description = "Copies Robolectric's Android framework jar where the tests read it."
        from(jar)
        into(layout.buildDirectory.dir("robolectric"))
    }
    val dir = layout.buildDirectory.dir("robolectric")
    tasks.withType<Test>().matching { it.name == "testAndroidHostTest" || it.name.endsWith("UnitTest") }.configureEach {
        inputs.files(sync).withPropertyName("robolectricAndroidAll").withPathSensitivity(PathSensitivity.NAME_ONLY)
        // why: an argument provider, so the machine's path is no part of the task's cache key
        jvmArgumentProviders.add(
            CommandLineArgumentProvider {
                listOf("-Drobolectric.offline=true", "-Drobolectric.dependency.dir=${dir.get().asFile.absolutePath}")
            },
        )
    }
}

/** Binds kotlin.test to JUnit 5 and runs the module's Android host tests on the JUnit Platform. */
fun Project.androidHostTestOnJUnitPlatform() {
    extensions.configure<KotlinMultiplatformAndroidComponentsExtension> {
        onVariants { variant -> variant.hostTests.values.forEach { it.configureTestTask { testTask -> testTask.useJUnitPlatform() } } }
    }
    // why: both test tasks use the JUnit Platform, so kotlin.test must bind to JUnit 5 here; :testing still pins the JUnit 4 variant for the other modules
    configurations.configureEach {
        resolutionStrategy.capabilitiesResolution.withCapability("org.jetbrains.kotlin:kotlin-test-framework-impl") {
            select(candidates.first { "junit5" in (it.variantName ?: "") || "junit5" in it.id.displayName })
        }
    }
}

/**
 * Compose Multiplatform for a module that draws UI: the Compose compiler plugin and the JetBrains Compose plugin, the stability configuration
 * (`config/compose/stability.conf`, for the Kotlin Multiplatform UI modules) and, in a Kotlin Multiplatform module, the Material 3 opt-ins every source set shares. Apply it next to a Kotlin plugin.
 */
class ComposePlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
            pluginManager.apply("org.jetbrains.compose")
            // why: the multiplatform UI modules share one stability file at the root, so a class one module marks stable stays stable where
            // another module reads it; the app modules have no shared UI types to mark
            // why: only a Kotlin Multiplatform module has Material 3 on its compile classpath (:app:ui-core, the feature modules, :app:sharedUI); in an app module the opt-in marker is unresolved, a warning that fails the build
            pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
                extensions.configure<ComposeCompilerGradlePluginExtension> {
                    stabilityConfigurationFiles.add(layout.settingsDirectory.file("config/compose/stability.conf"))
                }
                extensions.configure<KotlinMultiplatformExtension> {
                    sourceSets.configureEach {
                        languageSettings.optIn("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
                        // why: ADR 0014, the V2 window size classes, the pane scaffolds' navigators and pane expansion are still experimental
                        languageSettings.optIn("androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi")
                    }
                }
            }
        }
    }
}

/** Kotlin on the JVM with the catalog's JDK. */
class JvmPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")
            kotlinToolchain()
            appVersion()
            dependencyFloors()
        }
    }
}

/** The Android app with AGP's built-in Kotlin and the catalog's SDK levels and JDK. */
class AndroidApplicationPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.application")
            kotlinToolchain()
            appVersion()
            dependencyFloors()
            extensions.configure<ApplicationExtension> {
                compileSdk { catalogRelease(project) }
                defaultConfig {
                    minSdk = catalogVersion("android-minSdk")
                    targetSdk = catalogVersion("android-targetSdk")
                }
                lint { strictLint(project) }
            }
        }
    }
}

/** An Android test module (the baseline profile generator) with the catalog's SDK levels and JDK, detekt and warnings as errors. */
class AndroidTestPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.test")
            kotlinToolchain()
            appVersion()
            dependencyFloors()
            extensions.configure<TestExtension> {
                compileSdk { catalogRelease(project) }
                defaultConfig { targetSdk = catalogVersion("android-targetSdk") }
            }
            // why: AGP has no lint for a test module, and nothing else compiles it in check, so check compiles one variant for the
            // compiler's warnings-as-errors (ADR 0015); the generator itself runs on a managed device, outside CI
            tasks.named("check") { dependsOn("compileNonMinifiedReleaseKotlin") }
        }
    }
}
