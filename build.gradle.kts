// why: ADR 0018, the plugins below bring versions with advisories onto the build script classpath (the Android Gradle Plugin, Android lint,
// Kover's reporter), which the convention plugins' floors do not reach; the same file raises them here, each line's comment as its reason
buildscript {
    // why: the buildscript block cannot call build-logic, so this is a copy of parseDependencyFloors in
    // build-logic/convention/src/main/kotlin/DependencyFloors.kt; DependencyFloorsParityTest (build-logic) runs the lines from `var reason`
    // to the closing of `floors` below and fails when they read a file differently from it, so keep that span as it is
    var reason = ""
    val floors = file("gradle/dependency-floors.txt").readLines().map(String::trim).filter(String::isNotEmpty).mapNotNull { line ->
        if (line.startsWith("#")) null.also { reason = line.removePrefix("#").trim() } else line to reason
    }
    dependencies {
        constraints { floors.forEach { (floor, why) -> classpath(floor) { because("ADR 0018: $why") } } }
    }
}

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.aboutlibraries) apply false
    alias(libs.plugins.kover)
    alias(libs.plugins.spotless) apply false
    alias(libs.plugins.detekt) apply false
}

// why: one root report (build/reports/kover/report.xml) is the report coverageRatchet reads; androidApp is not measured, so its
// unit tests (Robolectric included) add no coverage and the Android app stays outside the ratchet (docs/testing.md).
// Each of these modules applies tyba.kover; :architecture has no main code to measure
val measured = listOf(":extension-api", ":sharedLogic", ":testing", ":sharedUI", ":desktopApp", ":harness")
dependencies { measured.forEach { kover(project(it)) } }

kover {
    reports {
        filters {
            excludes {
                // why: generated code (Compose resources, Room's DAO, migration and database implementations) has no test to write (ADR 0015)
                packages("io.gitlab.marcosfariasdev.tyba.sharedui.resources", "tyba.desktopapp.generated.resources")
                classes("*_Impl", "*_Impl$*", "*DatabaseConstructor", "*DatabaseConstructor$*")
            }
        }
    }
}

/** Fails when a module's line or branch coverage in the merged Kover report drops below its floor in [floors] (ADR 0015). */
abstract class CoverageRatchet : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
    abstract val report: RegularFileProperty

    @get:InputFile @get:PathSensitive(PathSensitivity.NONE)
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

tasks.register<CoverageRatchet>("coverageRatchet") {
    group = "verification"
    description = "Fails when a module's coverage drops below its floor in config/coverage/floors.properties."
    dependsOn("koverXmlReport")
    report.set(layout.buildDirectory.file("reports/kover/report.xml"))
    floors.set(layout.projectDirectory.file("config/coverage/floors.properties"))
    modules.set(measured.map { it.removePrefix(":") })
}
