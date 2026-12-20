import org.gradle.api.Plugin
import org.gradle.api.Project

/** Kover for a module whose tests the root coverage report measures; the root build aggregates it with kover(project(...)). */
class KoverPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        target.pluginManager.apply("org.jetbrains.kotlinx.kover")
    }
}
