import com.diffplug.gradle.spotless.SpotlessExtension
import com.diffplug.spotless.LineEnding
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.getByType

/** Spotless with ktlint for the module's Kotlin sources and build scripts; every base convention plugin applies it. */
class SpotlessPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.diffplug.spotless")
            val ktlint = extensions.getByType<VersionCatalogsExtension>().named("libs").findVersion("ktlint").get().requiredVersion
            extensions.configure<SpotlessExtension> {
                // why: the default (GIT_ATTRIBUTES) reads the repository through JGit while configuring, .git/HEAD included, so every new
                // commit invalidated CI's configuration cache entry; the repo has no .gitattributes, so that default resolved to LF anyway (#482)
                lineEndings = LineEnding.UNIX
                // why: ktlint's rules live in .editorconfig, which Spotless reads from the root project, so the ktlint CLI in
                // scripts/check/fast.sh formats the same way (#681)
                kotlin {
                    target("src/**/*.kt")
                    ktlint(ktlint)
                }
                kotlinGradle { ktlint(ktlint) }
            }
        }
    }
}
