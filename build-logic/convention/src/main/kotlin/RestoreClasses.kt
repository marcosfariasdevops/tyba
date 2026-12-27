import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Puts the classes under [prefix] back into the jars in [dir] as the compiler wrote them, from the jars the task read, as an action after ProGuard.
 *
 * ProGuard writes the stack maps of every class anew and got one wrong (#1620: a VerifyError at the first screen). The rules keep the
 * app's own classes whole, so the compiled ones are the same classes with the maps that are right.
 */
class RestoreClasses(private val dir: Provider<Directory>, private val prefix: String) : Action<Task> {
    override fun execute(task: Task) {
        val sources = task.inputs.files.files.filter { it.isFile && it.name.endsWith(".jar") }
        val origin = HashMap<String, File>()
        sources.forEach { jar -> ZipFile(jar).use { z -> z.entries().asSequence().map { it.name }.filter(::isOurs).forEach { origin.putIfAbsent(it, jar) } } }
        var restored = 0
        dir.get().asFile.listFiles { f -> f.name.endsWith(".jar") }!!.forEach { restored += restore(it, origin) }
        // why: a moved package or a changed task would leave ProGuard's classes in the package without a word
        check(restored > 0) { "no class under $prefix was put back into ${dir.get().asFile}" }
    }

    private fun isOurs(name: String) = name.startsWith(prefix) && name.endsWith(".class")

    private fun restore(jar: File, origin: Map<String, File>): Int {
        val ours = ZipFile(jar).use { z -> z.entries().asSequence().map { it.name }.filter(::isOurs).toList() }
        if (ours.isEmpty()) return 0
        val compiled = ours.groupBy { requireNotNull(origin[it]) { "$it of ${jar.name} is in no jar ProGuard read" } }
            .flatMap { (from, names) -> ZipFile(from).use { z -> names.map { name -> name to z.getInputStream(z.getEntry(name)).use { it.readBytes() } } } }.toMap()
        val tmp = File(jar.path + ".tmp")
        ZipFile(jar).use { z ->
            ZipOutputStream(tmp.outputStream()).use { zo ->
                z.entries().asSequence().forEach { e ->
                    zo.putNextEntry(ZipEntry(e.name))
                    zo.write(compiled[e.name] ?: z.getInputStream(e).use { it.readBytes() })
                    zo.closeEntry()
                }
            }
        }
        Files.move(tmp.toPath(), jar.toPath(), StandardCopyOption.REPLACE_EXISTING)
        return ours.size
    }
}
