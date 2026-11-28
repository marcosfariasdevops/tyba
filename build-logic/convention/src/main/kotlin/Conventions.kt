import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

private fun Project.catalogVersion(name: String): Int =
    extensions.getByType<VersionCatalogsExtension>().named("libs").findVersion(name).get().requiredVersion.toInt()

private fun Project.kotlinToolchain() {
    extensions.configure<KotlinProjectExtension>("kotlin") { jvmToolchain(catalogVersion("jdk")) }
    // why: a new compiler warning fails the build (#291); every main, test and Android compilation of the module goes through a compilation task
    tasks.withType<KotlinCompilationTask<*>>().configureEach { compilerOptions.allWarningsAsErrors.set(true) }
}

// why: runTest and TestScope, the test dispatchers and the Flow test helpers are ExperimentalCoroutinesApi; every test source set uses them
private const val TEST_OPT_IN = "kotlinx.coroutines.ExperimentalCoroutinesApi"

/** Kotlin Multiplatform with the jvm() target on the catalog's JDK. */
class KmpPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.multiplatform")
            kotlinToolchain()
            extensions.configure<KotlinMultiplatformExtension> {
                jvm()
                // why: Room's KSP-generated database constructor is an expect/actual class, which is still Beta
                compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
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
            val kotlin = extensions.getByType<KotlinMultiplatformExtension>() as ExtensionAware
            kotlin.extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
                namespace = "io.gitlab.marcosfariasdev.tyba." + project.name.lowercase().replace("-", "")
                compileSdk = catalogVersion("android-compileSdk")
                minSdk = catalogVersion("android-minSdk")
                // why: ADR 0099, no baseline and no rule turned off; a finding fails `check` (#294)
                lint {
                    warningsAsErrors = true
                    abortOnError = true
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
            extensions.configure<ApplicationExtension> {
                compileSdk = catalogVersion("android-compileSdk")
                defaultConfig {
                    minSdk = catalogVersion("android-minSdk")
                    targetSdk = catalogVersion("android-targetSdk")
                }
                // why: ADR 0099, no baseline and no rule turned off; a finding fails `check` (#294)
                lint {
                    warningsAsErrors = true
                    abortOnError = true
                }
            }
        }
    }
}
