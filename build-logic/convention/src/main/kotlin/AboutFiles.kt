import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Writes the About screen's CHANGELOG.md, LICENSE and version.txt into [outputDir]. The directory also holds libraries.json, which another
 * task writes, so only the three files are outputs and not the directory.
 */
@CacheableTask
abstract class AboutFiles : DefaultTask() {
    @get:Input abstract val version: Property<String>

    @get:Input abstract val changelog: Property<String>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val license: RegularFileProperty

    @get:Internal abstract val outputDir: DirectoryProperty

    @get:OutputFiles
    val outputFiles: List<File>
        get() = listOf("CHANGELOG.md", "LICENSE", "version.txt").map { outputDir.get().asFile.resolve(it) }

    @TaskAction
    fun write() {
        val out = outputDir.get().asFile.apply { mkdirs() }
        out.resolve("CHANGELOG.md").writeText(changelog.get())
        license.get().asFile.copyTo(out.resolve("LICENSE"), overwrite = true)
        out.resolve("version.txt").writeText(version.get())
    }
}
