import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/** Fails when a module's line or branch coverage in the merged Kover report drops below its floor in [floors] (ADR 0015). */
abstract class CoverageRatchet : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val report: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val floors: RegularFileProperty

    @get:Input
    abstract val modules: ListProperty<String>

    @TaskAction
    fun verify() {
        val floors = java.util.Properties().apply { floors.get().asFile.inputStream().use { load(it) } }
        val factory = javax.xml.parsers.DocumentBuilderFactory.newInstance()
        // why: the JaCoCo format declares a DTD the report does not ship; reading it would need the network
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
        val packages = factory.newDocumentBuilder().parse(report.get().asFile).getElementsByTagName("package")
        val counters = (0 until packages.length).map { packages.item(it) as org.w3c.dom.Element }.map { pkg ->
            val own = (0 until pkg.childNodes.length).map { pkg.childNodes.item(it) }
                .filterIsInstance<org.w3c.dom.Element>().filter { it.tagName == "counter" }
                .associate { it.getAttribute("type") to (it.getAttribute("covered").toLong() to it.getAttribute("missed").toLong()) }
            pkg.getAttribute("name") to own
        }
        val floorModules = floors.stringPropertyNames().filter { it.endsWith(".package") }.map { it.removeSuffix(".package") }.toSet()
        val failures = (modules.get().toSet() + floorModules).sorted().flatMap { module ->
            val missing = listOf("package", "line", "branch").filter { floors.getProperty("$module.$it") == null }
            if (module !in modules.get()) return@flatMap listOf("$module has floors but is not a measured module")
            if (missing.isNotEmpty()) return@flatMap listOf("$module has no ${missing.joinToString(", ") { "$module.$it" }} in config/coverage/floors.properties")
            val prefix = floors.getProperty("$module.package")
            val mine = counters.filter { (name, _) -> name == prefix || name.startsWith("$prefix/") }.map { it.second }
            if (mine.isEmpty()) return@flatMap listOf("$module: no classes under $prefix in the report: renamed or excluded?")
            listOf("LINE" to "line", "BRANCH" to "branch").mapNotNull { (type, key) ->
                val covered = mine.sumOf { it[type]?.first ?: 0 }
                val total = covered + mine.sumOf { it[type]?.second ?: 0 }
                // why: a module may have no branches at all, but no lines under its package means the report is wrong
                if (total == 0L && type == "LINE") return@mapNotNull "$module has no lines under $prefix in the report"
                val percent = if (total == 0L) 100.0 else 100.0 * covered / total
                val floor = floors.getProperty("$module.$key").toDouble()
                val shown = "%.2f".format(java.util.Locale.ROOT, percent)
                logger.lifecycle("$module $key coverage $shown% (floor $floor%)")
                when {
                    percent < floor -> "$module $key coverage $shown% is below its floor of $floor%"
                    percent >= floor + 1 -> null.also { logger.lifecycle("  raise $module.$key to ${"%.1f".format(java.util.Locale.ROOT, percent - 0.5)} in config/coverage/floors.properties") }
                    else -> null
                }
            }
        }
        if (failures.isNotEmpty()) throw GradleException(failures.joinToString("\n"))
    }
}
