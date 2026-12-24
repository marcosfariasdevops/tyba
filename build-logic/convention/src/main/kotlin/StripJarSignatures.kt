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

/** Rewrites [jar] without the entries whose name [drop] picks; a jar with none stays as it is. */
internal fun dropEntries(jar: File, drop: (String) -> Boolean) {
    val names = ZipFile(jar).use { z -> z.entries().asSequence().map { it.name }.toList() }
    if (names.none(drop)) return
    val tmp = File(jar.path + ".tmp")
    ZipFile(jar).use { z ->
        ZipOutputStream(tmp.outputStream()).use { zo ->
            z.entries().asSequence().filterNot { drop(it.name) }.forEach { e ->
                zo.putNextEntry(ZipEntry(e.name))
                z.getInputStream(e).use { it.copyTo(zo) }
                zo.closeEntry()
            }
        }
    }
    // why: on Windows renameTo leaves a file that is there and only answers false, so the signatures stayed in the package (#1620)
    Files.move(tmp.toPath(), jar.toPath(), StandardCopyOption.REPLACE_EXISTING)
}

/**
 * Removes the signature files from the jars in [dir], as an action after ProGuard.
 *
 * ProGuard rewrites every class, so a signed jar (BouncyCastle) no longer matches its signature and the JVM refuses to load it;
 * OpenJDK does not need a signed JCE provider, so the signature files go.
 */
class StripJarSignatures(private val dir: Provider<Directory>) : Action<Task> {
    override fun execute(task: Task) {
        val signature = Regex("META-INF/[^/]+\\.(SF|RSA|DSA|EC)")
        dir.get().asFile.listFiles { f -> f.name.endsWith(".jar") }!!.forEach { jar -> dropEntries(jar, signature::matches) }
    }
}
