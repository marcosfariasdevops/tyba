import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** Writes the ProGuard `-libraryjars` lines that read the JDK's classes from the `*.jmod` files in [jmods]. */
// why: the lines name each jmod by its absolute path, so the output is only valid in this checkout and is not worth caching
@DisableCachingByDefault(because = "the output holds absolute paths of this checkout")
abstract class ProguardJdk : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.ABSOLUTE)
    abstract val jmods: DirectoryProperty

    @get:OutputFile abstract val out: RegularFileProperty

    @TaskAction
    fun write() {
        out.get().asFile.writeText(
            jmods.get().asFile.listFiles()!!.filter { it.name.endsWith(".jmod") }.sorted()
                .joinToString("\n") { "-libraryjars '${it.absolutePath}'(!**.jar;!module-info.class)" } + "\n",
        )
    }
}
