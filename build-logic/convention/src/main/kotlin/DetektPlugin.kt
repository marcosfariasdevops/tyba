import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType

/**
 * detekt with the bug-finding rule sets and the Compose rules (ADR 0108), configured by `config/detekt/detekt.yml`, with no baseline.
 * `check` runs the type-resolved tasks too, since the plain `detekt` task skips every rule that needs types (#351).
 */
class DetektPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("dev.detekt")
            val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
            extensions.configure<DetektExtension> {
                buildUponDefaultConfig.set(true)
                config.setFrom(rootProject.file("config/detekt/detekt.yml"))
                source.setFrom(layout.projectDirectory.dir("src"))
                parallel.set(true)
            }
            dependencies { add("detektPlugins", libs.findLibrary("compose-rules-detekt").get()) }
            // why: on the Android app, detektMain, detektTest and the release variants would make `check` build a release variant (ADR 0109);
            // the baseline profile module has only release variants, and `check` already compiles nonMinifiedRelease, so only that one runs
            val androidApp = pluginManager.hasPlugin("com.android.application")
            val androidTest = pluginManager.hasPlugin("com.android.test")
            val typeResolved =
                tasks.withType(Detekt::class.java).matching {
                    it.name != "detekt" &&
                        !it.name.endsWith("SourceSet") &&
                        !(androidApp && (it.name.contains("Release") || it.name == "detektMain" || it.name == "detektTest")) &&
                        !(androidTest && it.name != "detektNonMinifiedRelease")
                }
            tasks.named("check") { dependsOn(typeResolved) }
        }
    }
}

