import org.gradle.api.Project
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import java.nio.file.Path

/** A Gradle project over [dir], the way the task types see one when a build runs them (injected services, a temporary directory). */
internal fun project(dir: Path): Project = ProjectBuilder.builder().withProjectDir(dir.toFile()).build()

/** The repository root, which the build script passes as a system property. */
internal fun repositoryRoot(): File = File(checkNotNull(System.getProperty("tyba.root")) { "tyba.root is set by build-logic/convention/build.gradle.kts" })
