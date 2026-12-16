import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** Kover for a module whose tests the root coverage report measures; the root build aggregates it with kover(project(...)). */
class KoverPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlinx.kover")
            // why: shots and journey render the real App (screenshots, verify-tyba) and need -P inputs, so they are no unit tests to measure
            extensions.configure<KoverProjectExtension> {
                currentProject { instrumentation { disabledForTestTasks.addAll("shots", "journey") } }
            }
        }
    }
}
