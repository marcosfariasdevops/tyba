import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension

private fun Project.catalogVersion(name: String): Int =
    extensions.getByType<VersionCatalogsExtension>().named("libs").findVersion(name).get().requiredVersion.toInt()

private fun Project.kotlinToolchain() =
    extensions.configure<KotlinProjectExtension>("kotlin") { jvmToolchain(catalogVersion("jdk")) }

/** Kotlin Multiplatform with the jvm() target on the catalog's JDK. */
class KmpPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.multiplatform")
            kotlinToolchain()
            extensions.configure<KotlinMultiplatformExtension> { jvm() }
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
            }
        }
    }
}
