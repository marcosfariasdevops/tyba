import org.gradle.api.Action
import org.gradle.api.DefaultTask
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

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

/**
 * Removes the signature files from the jars in [dir], as the last action of ProGuard's task.
 *
 * ProGuard rewrites every class, so a signed jar (BouncyCastle) no longer matches its signature and the JVM refuses to load it;
 * OpenJDK does not need a signed JCE provider, so the signature files go.
 */
class StripJarSignatures(private val dir: Provider<Directory>) : Action<Task> {
    override fun execute(task: Task) {
        val signature = Regex("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")
        dir.get().asFile.listFiles { f -> f.name.endsWith(".jar") }!!.forEach { jar ->
            val names = ZipFile(jar).use { z -> z.entries().asSequence().map { it.name }.toList() }
            if (names.none { signature.matches(it) }) return@forEach
            val tmp = File(jar.path + ".tmp")
            ZipFile(jar).use { z ->
                ZipOutputStream(tmp.outputStream()).use { zo ->
                    z.entries().asSequence().filterNot { signature.matches(it.name) }.forEach { e ->
                        zo.putNextEntry(ZipEntry(e.name))
                        z.getInputStream(e).use { it.copyTo(zo) }
                        zo.closeEntry()
                    }
                }
            }
            tmp.renameTo(jar)
        }
    }
}
