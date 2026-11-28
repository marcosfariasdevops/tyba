import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType

/** detekt with its default rules and the Compose rules, configured by `config/detekt/detekt.yml`, with no baseline. */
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
            // why: detekt joins `check` once its count is zero (ADR 0099, #293); until then `./gradlew detekt` is a measurement
            tasks.matching { it.name == "check" }.configureEach {
                setDependsOn(dependsOn.filterNot { dep -> dep.toString().contains("detekt") })
            }
            dependencies { add("detektPlugins", libs.findLibrary("compose-rules-detekt").get()) }
        }
    }
}
