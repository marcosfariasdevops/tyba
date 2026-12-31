import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.attributes.Usage
import org.gradle.api.file.FileCollection
import org.gradle.api.tasks.Sync
import org.gradle.kotlin.dsl.apply
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.register
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

// why: the attribute that pairs a UI module's consumable asset copy with the shell's resolvable configuration; no other variant carries it
private const val HOST_TEST_RESOURCES_USAGE = "tyba-compose-resources"

/**
 * A UI module the `sharedUI` shell builds on (`ui-core`, a feature module): [KmpLibraryPlugin], `tyba.kover` and `tyba.compose`, Android
 * resources for its Compose resources, and the `composeResourcesForHostTests` configuration the shell's Android host test reads its strings
 * and fonts from ([hostTestComposeResourcesOf]).
 */
class UiLibraryPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            apply<KmpLibraryPlugin>()
            pluginManager.apply("tyba.kover")
            pluginManager.apply("tyba.compose")
            extensions.configure<KotlinMultiplatformExtension> {
                targets.withType(KotlinMultiplatformAndroidLibraryTarget::class.java).configureEach {
                    androidResources { enable = true }
                }
            }
            // why: sharedUI's Android host test reads Compose resources from the classpath, and Isolated Projects keeps it from naming this module's
            // copy task. A consumable configuration hands out a copy of this module's Android main asset copy, which holds the strings under
            // composeResources/<package>/; the plugin registers its copy task (an internal class) once the Android variant exists, so it is matched
            // lazily by name
            val copy = tasks.register<Sync>("hostTestComposeResources") {
                from(tasks.named { it.startsWith("copy") && it.endsWith("ComposeResourcesToAndroidAssets") && "Test" !in it })
                into(layout.buildDirectory.dir("hostTestComposeResources"))
            }
            configurations.consumable("composeResourcesForHostTests") {
                attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>(HOST_TEST_RESOURCES_USAGE)) }
                outgoing.artifact(copy)
            }
        }
    }
}

/**
 * Adds `skiaMain`, code over Skia's own API that every Compose target but Android shares: the JVM's and, with `-Pios`, iOS's. Without iOS it
 * holds only files of the JVM compilation.
 */
fun KotlinMultiplatformExtension.skiaSourceSet() {
    val skia = sourceSets.create("skiaMain") { dependsOn(sourceSets.getByName("commonMain")) }
    sourceSets.matching { it.name == "jvmMain" || it.name == "iosMain" }.configureEach { dependsOn(skia) }
}

/**
 * The Compose resources of the UI [modules] (type-safe accessors of `tyba.ui.library` modules, `projects.app.uiCore`) for the shell's Android host test classpath: a
 * resolvable configuration carries their asset copies and build dependencies across projects without reaching into their tasks.
 */
fun Project.hostTestComposeResourcesOf(vararg modules: ProjectDependency): FileCollection {
    // why: Gradle takes dependencies only on a dependency scope configuration, which a resolvable one extends to resolve them
    val declared = configurations.dependencyScope("moduleComposeResourcesForHostTests")
    modules.forEach { dependencies.add(declared.name, it) }
    val resources = configurations.resolvable("moduleComposeResourcesForHostTestsFiles") {
        extendsFrom(declared)
        attributes { attribute(Usage.USAGE_ATTRIBUTE, objects.named<Usage>(HOST_TEST_RESOURCES_USAGE)) }
    }
    return files(resources.map { it.incoming.files })
}
