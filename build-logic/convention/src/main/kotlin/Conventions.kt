import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.dsl.Lint
import com.android.build.api.dsl.TestExtension
import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.artifacts.component.ModuleComponentSelector
import org.gradle.api.attributes.java.TargetJvmEnvironment
import org.gradle.api.plugins.ExtensionAware
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

private fun Project.catalogVersion(name: String): Int = catalogString(name).toInt()

private fun Project.catalogString(name: String): String = extensions.getByType<VersionCatalogsExtension>().named("libs").findVersion(name).get().requiredVersion

// why: Google publishes the JVM (desktop) variant of these AndroidX Compose groups only up to 1.7; Compose Multiplatform publishes the current
// one under org.jetbrains.compose.<same suffix>, at the catalog's compose version
private val composeGroupsPublishedByJetBrains = setOf("ui", "foundation", "animation", "material").map { "androidx.compose.$it" }.toSet()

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
        val tmp = temporaryDir
        systemProperty("java.io.tmpdir", tmp.absolutePath)
        doFirst { tmp.listFiles()?.forEach { it.deleteRecursively() } }
        // why: the short format names only the exception and the test's first line, which a helper shares between many waits; the message
        // and the stack say which wait timed out, and a flaky failure on a runner is often the only evidence there is (#566)
        testLogging { exceptionFormat = TestExceptionFormat.FULL }
    }
}

// why: ADR 0015, no baseline and no rule turned off; a finding fails `check` (#294). One lint.xml holds the ignores for dependency jars
private fun Lint.strictLint(project: Project) {
    warningsAsErrors = true
    abortOnError = true
    lintConfig = project.isolated.rootProject.projectDirectory.file("config/lint/lint.xml").asFile
}

// why: runTest and TestScope, the test dispatchers and the Flow test helpers are ExperimentalCoroutinesApi; every test source set uses them
private const val TEST_OPT_IN = "kotlinx.coroutines.ExperimentalCoroutinesApi"

/** Kotlin Multiplatform with the jvm() target on the catalog's JDK. */
class KmpPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.multiplatform")
            kotlinToolchain()
            appVersion()
            dependencyFloors()
            extensions.configure<KotlinMultiplatformExtension> {
                jvm()
                sourceSets.matching { it.name.endsWith("Test") }.configureEach { languageSettings.optIn(TEST_OPT_IN) }
            }
        }
    }
}

/** [KmpPlugin] plus the Android library target, namespaced `io.gitlab.marcosfariasdev.tyba.<project name, lowercase, no dashes>`. */
class KmpLibraryPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            apply<KmpPlugin>()
            pluginManager.apply("com.android.kotlin.multiplatform.library")
            // why: ADR 0002, code the JVM and Android targets share byte for byte sits in jvmSharedMain; the rest of the default hierarchy stays
            extensions.configure<KotlinMultiplatformExtension> {
                applyDefaultHierarchyTemplate {
                    common {
                        group("jvmShared") {
                            withJvm()
                            // why: withAndroidTarget matches only the old Android target, not the one of com.android.kotlin.multiplatform.library
                            withCompilations { it.platformType == KotlinPlatformType.androidJvm }
                        }
                    }
                }
            }
            // why: the Kotlin Multiplatform Android library plugin registers no lint task of its own; com.android.lint adds lint to check (#348)
            pluginManager.apply("com.android.lint")
            // why: com.android.lint also lints the jvm target, where Room's generated DAOs and the JetBrains AndroidX artifacts read as restricted API; Android Lint is for the Android target (#348)
            tasks.matching { it.name.startsWith("lint") && "Jvm" in it.name }.configureEach { enabled = false }
            val kotlin = extensions.getByType<KotlinMultiplatformExtension>() as ExtensionAware
            kotlin.extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
                namespace = "io.gitlab.marcosfariasdev.tyba." + project.name.lowercase().replace("-", "")
                compileSdk = catalogVersion("android-compileSdk")
                minSdk = catalogVersion("android-minSdk")
                lint { strictLint(project) }
            }
        }
    }
}

/** Enables the Android library's host compilation of commonTest for an opt-in module. */
fun KotlinMultiplatformExtension.enableAndroidHostTest() {
    (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") { withHostTest {} }
}

/**
 * Runs the module's Android host tests on JVM variants of the libraries whose Android variant needs a device. [libraries] are module
 * coordinates ("group:name"), [groups] are group prefixes; [excludes] are (group, module) pairs dropped from the host classpaths.
 * Also binds kotlin.test to JUnit 5 and runs the host task on the JUnit Platform.
 */
fun Project.androidHostTestOnJvmVariants(libraries: Set<String>, groups: List<String> = emptyList(), excludes: List<Pair<String, String>> = emptyList()) {
    val hostJvm = objects.named<TargetJvmEnvironment>(TargetJvmEnvironment.STANDARD_JVM)
    val composeVersion = catalogString("compose")
    extensions.configure<KotlinMultiplatformAndroidComponentsExtension> {
        onVariants { variant ->
            variant.hostTests.values.forEach { hostTest ->
                listOf(hostTest.compileConfiguration, hostTest.runtimeConfiguration).forEach { configuration ->
                    excludes.forEach { (group, module) -> configuration.exclude(mapOf("group" to group, "module" to module)) }
                    configuration.resolutionStrategy.dependencySubstitution {
                        all {
                            val dependency = requested as? ModuleComponentSelector
                            if (dependency != null && (dependency.moduleIdentifier.toString() in libraries || groups.any { dependency.group.startsWith(it) })) {
                                // why: an Android-only library (activity-compose under FileKit) asks for androidx.compose.ui, whose JVM variant stops at the
                                // stale ui-desktop 1.7.0 and would sit beside the Compose Multiplatform classes; the JetBrains module of the same name replaces it
                                val target = if (dependency.group in composeGroupsPublishedByJetBrains) {
                                    module("org.jetbrains.compose.${dependency.group.removePrefix("androidx.compose.")}:${dependency.module}:$composeVersion")
                                } else {
                                    dependency
                                }
                                // why: use the JVM variant (fixtures, JNI libraries, HTTP client, UI host) instead of the Android one
                                useTarget(
                                    variant(target) {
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
                hostTest.configureTestTask { testTask -> testTask.useJUnitPlatform() }
            }
        }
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
 * (`compose-stability.conf` in the module, when it has one) and, in a Kotlin Multiplatform module, the Material 3 opt-ins every source set shares. Apply it next to a Kotlin plugin.
 */
class ComposePlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
            pluginManager.apply("org.jetbrains.compose")
            // why: only :sharedUI has a compose-stability.conf; the file is looked up when the plugin applies, because the compiler extension takes the file list at configuration and a missing file would fail the build
            val stability = layout.projectDirectory.file("compose-stability.conf")
            extensions.configure<ComposeCompilerGradlePluginExtension> {
                if (stability.asFile.exists()) stabilityConfigurationFiles.add(stability)
            }
            // why: only a Kotlin Multiplatform module has Material 3 on its compile classpath (:sharedUI); in an app module the opt-in marker is unresolved, a warning that fails the build
            pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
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
            extensions.configure<KotlinProjectExtension>("kotlin") {
                sourceSets.matching { it.name == "test" }.configureEach { languageSettings.optIn(TEST_OPT_IN) }
            }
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
                compileSdk = catalogVersion("android-compileSdk")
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
                compileSdk = catalogVersion("android-compileSdk")
                defaultConfig { targetSdk = catalogVersion("android-targetSdk") }
            }
            // why: AGP has no lint for a test module, and nothing else compiles it in check, so check compiles one variant for the
            // compiler's warnings-as-errors (ADR 0015); the generator itself runs on a managed device, outside CI
            tasks.named("check") { dependsOn("compileNonMinifiedReleaseKotlin") }
        }
    }
}
