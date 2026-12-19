import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import javax.inject.Inject

/**
 * Writes the About screen's CHANGELOG.md, LICENSE and version.txt into files/about under [outputDir], which lives in the build directory.
 */
@CacheableTask
abstract class AboutFiles : DefaultTask() {
    @get:Input abstract val version: Property<String>

    @get:Input abstract val changelog: Property<String>

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val license: RegularFileProperty

    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        val out = outputDir.get().asFile.resolve("files/about").apply { mkdirs() }
        out.resolve("CHANGELOG.md").writeText(changelog.get())
        license.get().asFile.copyTo(out.resolve("LICENSE"), overwrite = true)
        out.resolve("version.txt").writeText(version.get())
    }
}

/**
 * Merges the module's Compose [sourceDir] and the generated About [aboutDir] with [libraries] into [outputDir], the custom Compose
 * resources directory, keeping the About files under files/about as the About screen and tray read them.
 */
@CacheableTask
abstract class AboutComposeResources : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceDir: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val aboutDir: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val libraries: RegularFileProperty

    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @get:Inject abstract val fs: FileSystemOperations

    @TaskAction
    fun merge() {
        fs.sync {
            from(sourceDir)
            from(aboutDir)
            into(outputDir)
        }
        val about = outputDir.get().asFile.resolve("files/about").apply { mkdirs() }
        libraries.get().asFile.copyTo(about.resolve("libraries.json"), overwrite = true)
    }
}
