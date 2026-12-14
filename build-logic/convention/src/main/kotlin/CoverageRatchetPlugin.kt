import org.gradle.api.Plugin
import org.gradle.api.Project

/** The root build's `coverageRatchet`: [CoverageRatchet] over the merged Kover report and config/coverage/floors.properties; the root sets its modules. */
class CoverageRatchetPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            tasks.register("coverageRatchet", CoverageRatchet::class.java) {
                group = "verification"
                description = "Fails when a module's coverage drops below its floor in config/coverage/floors.properties."
                dependsOn("koverXmlReport")
                report.set(layout.buildDirectory.file("reports/kover/report.xml"))
                floors.set(layout.projectDirectory.file("config/coverage/floors.properties"))
            }
        }
    }
}
