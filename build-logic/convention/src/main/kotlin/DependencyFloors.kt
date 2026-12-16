import org.gradle.api.Project

/** One line of `gradle/dependency-floors.txt`: the lowest version Gradle may resolve for [module], and why (the comment above it). */
internal data class DependencyFloor(val module: String, val version: String, val reason: String)

/** Reads `gradle/dependency-floors.txt`: each `group:name:version` line gets the last comment line above it as its reason (ADR 0018). */
internal fun parseDependencyFloors(text: String): List<DependencyFloor> {
    var reason = ""
    return text.lines().map(String::trim).filter(String::isNotEmpty).mapNotNull { line ->
        if (line.startsWith("#")) {
            reason = line.removePrefix("#").trim()
            null
        } else {
            DependencyFloor(line.substringBeforeLast(':'), line.substringAfterLast(':'), reason)
        }
    }
}

/**
 * ADR 0018: every resolvable configuration of the module, the ones plugins create included, resolves at least the version
 * `gradle/dependency-floors.txt` names. The floors are dependency constraints in one `dependencyFloors` bucket that each resolvable
 * configuration extends; a constraint only raises a module the graph already holds, and a request for more wins.
 */
internal fun Project.dependencyFloors() {
    val file = isolated.rootProject.projectDirectory.file("gradle/dependency-floors.txt")
    val floors = parseDependencyFloors(providers.fileContents(file).asText.get())
    val bucket = configurations.dependencyScope("dependencyFloors").get().apply {
        description = "The version floors of gradle/dependency-floors.txt (ADR 0018)."
        floors.forEach { floor ->
            dependencyConstraints.add(
                this@dependencyFloors.dependencies.constraints.create("${floor.module}:${floor.version}") { because("ADR 0018: ${floor.reason}") },
            )
        }
    }
    // why: each configuration extends the bucket when it first resolves, once its roles are final: plugins create classpaths that extend
    // no bucket of ours (lint, Kover, detekt) and AGP replaces its variant classpaths' parents, and a bucket that implementation extended
    // would also reach the consumable apiElements and runtimeElements, which would publish the floors. Only androidApp's variant
    // RuntimeElements still carry them, because AGP makes them extend the runtime classpath; an app publishes nothing
    configurations.configureEach {
        val configuration = this
        withDependencies { if (configuration.isCanBeResolved) configuration.extendsFrom(bucket) }
    }
}
