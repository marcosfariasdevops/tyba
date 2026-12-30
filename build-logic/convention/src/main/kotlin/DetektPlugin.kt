import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.getByType
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * detekt with the bug-finding rule sets and the Compose rules (ADR 0015), configured by `config/detekt/detekt.yml`, with no baseline.
 * `check` runs only the type-resolved tasks (through `detektChecks`), since the plain `detekt` task skips every rule that needs types (#351);
 * the plain task still exists for a quick run by hand but is not part of `check` (#438).
 */
class DetektPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("dev.detekt")
            val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")
            extensions.configure<DetektExtension> {
                buildUponDefaultConfig.set(true)
                config.setFrom(layout.settingsDirectory.file("config/detekt/detekt.yml"))
                source.setFrom(layout.projectDirectory.dir("src"))
                parallel.set(true)
            }
            // why: the type-resolved tasks take every source dir of their compilation, generated ones included; KSP's Room constructor and
            // the Compose resource accessors are `actual`s of `expect`s in commonMain, which detekt analyses as one module, so they only
            // added compiler errors (85 to 81 in sharedLogic, 66 to 51 in sharedUI, #482). The rest are upstream: detekt loads no compiler
            // plugin, so kotlinx.serialization's serializer() never resolves (detekt#7531), and commonMain's own expect/actual pairs
            // collide in one module
            val generated = layout.buildDirectory.dir("generated")
            tasks.withType(Detekt::class.java).configureEach { exclude { it.file.startsWith(generated.get().asFile) } }
            dependencies { add("detektPlugins", libs.findLibrary("compose-rules-detekt").get()) }
            // why: in a multiplatform module the Android main task analysed commonMain a second time, after the JVM main task, and commonMain
            // holds nearly all the code (#547). It keeps the Android sources only, with the Android compilation's classes among its libraries so
            // they still resolve commonMain's types; a module without Android sources skips it
            pluginManager.withPlugin("com.android.kotlin.multiplatform.library") {
                val kotlin = extensions.getByType<KotlinMultiplatformExtension>()
                tasks.withType(Detekt::class.java).matching { it.name == "detektMainAndroid" }.configureEach {
                    setSource(layout.projectDirectory.dir("src/androidMain/kotlin"))
                    libraries.from(kotlin.targets.getByName("android").compilations.getByName("main").output.classesDirs)
                }
            }
            // why: on the Android app, detektMain, detektTest and the release variants would make `check` build a release variant (ADR 0015);
            // the baseline profile module has only release variants, and `check` already compiles nonMinifiedRelease, so only that one runs;
            // androidApp keeps detektDebugUnitTest (#1294), and its AndroidTest variant has no sources to analyse
            val androidApp = pluginManager.hasPlugin("com.android.application")
            val androidTest = pluginManager.hasPlugin("com.android.test")
            val typeResolved =
                tasks.withType(Detekt::class.java).matching {
                    it.name != "detekt" &&
                        !it.name.endsWith("SourceSet") &&
                        !(
                            androidApp && (
                                it.name.contains("Release") || it.name == "detektMain" || it.name == "detektTest" ||
                                    it.name.endsWith("AndroidTest")
                                )
                            ) &&
                        !(androidTest && it.name != "detektNonMinifiedRelease")
                }
            val detektChecks =
                tasks.register("detektChecks") {
                    group = "verification"
                    description = "Runs every detekt task that check runs: the type-resolved ones."
                    dependsOn(typeResolved)
                }
            // why: detekt resolves types only on the JVM, so an iOS source set has no type-resolved task and detektChecks reads none of its
            // code; the ios job runs these with -Pios, without which there is no such source set and nothing to do (#1689). By name, so a detekt that
            // renames them fails the job instead of leaving it green with nothing analysed
            tasks.register("detektIosChecks") {
                group = "verification"
                description = "Runs detekt over the iOS source sets, which a build has only with -Pios."
                // why: a provider, since this task can be created before the module declares its targets
                dependsOn(
                    provider {
                        val ios = project.extensions.findByType(KotlinMultiplatformExtension::class.java)?.targets?.findByName("iosArm64")
                        if (ios == null) emptyList() else listOf("detektIosMainSourceSet", "detektIosTestSourceSet")
                    },
                )
            }
            // why: the plain detekt task skips every rule that needs types, and the type-resolved tasks run every rule on every source set, so in check it only repeated their work (#438)
            tasks.named("check") { setDependsOn(dependsOn.filterNot { it is TaskProvider<*> && it.name == "detekt" } + detektChecks) }
        }
    }
}
