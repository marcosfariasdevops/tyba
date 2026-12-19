import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.file.Directory
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.jvm.KotlinJvmTarget

/**
 * Mutation testing with PIT over a Kotlin Multiplatform module's jvm target: `./gradlew :<module>:pitest [-Ppitest.packages=history.*,sync.*]
 * [-Ppitest.targetTests=*HandoffTest] [-Ppitest.threshold=50]`. Packages are under `io.gitlab.marcosfariasdev.tyba.<project name, lowercase, no dashes>`;
 * below the threshold's percentage of killed mutants it fails. Reports to build/reports/pitest.
 */
// why: info.solidsoft.pitest only registers its tasks on the java and Android plugins, so it does nothing on a Kotlin Multiplatform module; this runs PIT's command line over the jvm target instead
// why: Mutation testing, too slow for check, so the nightly workflow runs it (ADR 0015)
class PitestPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            val pitestDependencies = configurations.dependencyScope("pitestDependencies")
            val pitest = configurations.resolvable("pitest") { extendsFrom(pitestDependencies) }
            val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
            for (alias in listOf("pitest-command-line", "pitest-junit5", "junit-jupiter-engine", "junit-platform-launcher")) {
                dependencies.add(pitestDependencies.name, libs.findLibrary(alias).get())
            }
            val basePackage = "io.gitlab.marcosfariasdev.tyba." + name.lowercase().replace("-", "")
            pluginManager.withPlugin("org.jetbrains.kotlin.multiplatform") {
                val kotlin = extensions.getByType<KotlinMultiplatformExtension>()
                kotlin.targets.withType(KotlinJvmTarget::class.java).configureEach {
                    val jvm = this
                    tasks.register<JavaExec>("pitest") {
                        group = "verification"
                        description = "Mutates :${project.name}'s jvm classes and reports the mutants its jvmTest tests do not kill."
                        classpath = files(pitest)
                        mainClass.set("org.pitest.mutationtest.commandline.MutationCoverageReport")
                        val main = jvm.compilations.getByName("main")
                        val test = jvm.compilations.getByName("test")
                        dependsOn(test.compileTaskProvider)
                        jvmArgs("-Xmx768m")
                        val tmpDir = layout.buildDirectory.dir("tmp/pitest")
                        // why: PIT's minions take it as java.io.tmpdir and need it to exist; the argument provider only reads it
                        doFirst { tmpDir.get().asFile.mkdirs() }
                        // why: the build script adds source dirs such as generated tracker client ids after the plugins block, so read them when the task is configured
                        val sources = files(listOf("commonMain", "jvmSharedMain", "jvmMain").mapNotNull { kotlin.sourceSets.findByName(it)?.kotlin?.srcDirs })
                        argumentProviders.add(
                            PitestArguments(
                                classpath = files(test.output.allOutputs, main.output.allOutputs, test.runtimeDependencyFiles, pitest),
                                mutable = main.output.classesDirs,
                                sources = sources,
                                packages = providers.gradleProperty("pitest.packages").orElse("*").map { p -> p.split(",").map { "$basePackage.$it" } },
                                tests = providers.gradleProperty("pitest.targetTests").orElse("$basePackage.*"),
                                threshold = providers.gradleProperty("pitest.threshold").orElse("0").map { it.toInt() },
                                reportDir = layout.buildDirectory.dir("reports/pitest"),
                                tmpDir = tmpDir,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** PIT's arguments for the jvm target: the classes it mutates, the tests it runs and the classpath of both. */
class PitestArguments(
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) val classpath: FileCollection,
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) val sources: FileCollection,
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) val mutable: FileCollection,
    @get:Input val packages: Provider<List<String>>,
    @get:Input val tests: Provider<String>,
    @get:Input val threshold: Provider<Int>,
    @get:OutputDirectory val reportDir: Provider<Directory>,
    @get:Internal val tmpDir: Provider<Directory>,
) : CommandLineArgumentProvider {
    override fun asArguments() = listOf(
        "--targetClasses", packages.get().joinToString(","),
        "--targetTests", tests.get(),
        // why: generated code is not counted (ADR 0015), and a mutated serializer's decodeElementIndex loop spins until PIT's timeout
        "--excludedClasses", "*_Impl,*_Impl\$*,*\$\$serializer",
        // why: a mutant that loops forever costs the timeout and a new minion; the tests take milliseconds, so 2 s is ample (default 4 s)
        "--timeoutConst", "2000",
        "--classPath", classpath.files.joinToString(","),
        // why: without it a package glob such as groups.A* also mutates the tests (AutoCategoryTest), whose mutants hang
        "--mutableCodePaths", mutable.files.joinToString(","),
        "--sourceDirs", sources.files.joinToString(","),
        "--reportDir", reportDir.get().asFile.path,
        "--outputFormats", "HTML,XML",
        "--timestampedReports", "false",
        "--threads", "2",
        "--jvmArgs", "-Xmx768m,-Djava.io.tmpdir=${tmpDir.get().asFile.path}",
        "--mutationThreshold", threshold.get().toString(),
    )
}
