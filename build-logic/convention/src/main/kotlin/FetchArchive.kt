import org.gradle.api.DefaultTask
import org.gradle.api.file.ArchiveOperations
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.file.RelativePath
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import javax.inject.Inject

/**
 * Downloads the archive at [url], checks it against [sha256] and extracts each member named in [entries] (member path to file path, which
 * may have folders) into [into], executable; with no [entries] the archive itself goes there, as it is. An archive already in the task's directory is reused only while it still matches [sha256]. A `.7z` is unpacked with the `7z` command, a `.zip`, a `.jar` and a `.tar.gz` by Gradle.
 */
// why: cacheable, so a new worktree takes the files from the build cache instead of downloading them again
@CacheableTask
abstract class FetchArchive : DefaultTask() {
    @get:Input abstract val url: Property<String>

    @get:Input abstract val sha256: Property<String>

    @get:Input abstract val entries: MapProperty<String, String>

    @get:OutputDirectory abstract val into: DirectoryProperty

    @get:Inject abstract val fs: FileSystemOperations

    @get:Inject abstract val archives: ArchiveOperations

    @get:Inject abstract val exec: ExecOperations

    @get:Inject abstract val objects: ObjectFactory

    @TaskAction
    fun fetch() {
        val archive = temporaryDir.resolve(url.get().substringAfterLast('/'))
        // why: a cached archive is checked again, so one damaged or replaced since its download is fetched afresh instead of unpacked
        if (!archive.exists() || sha256(archive) != sha256.get()) {
            val part = File(archive.path + ".part")
            URI(url.get()).toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            val got = sha256(part)
            check(got == sha256.get()) { "checksum mismatch for ${url.get()}: $got, want ${sha256.get()}" }
            archive.delete()
            part.renameTo(archive)
        }
        val wanted = entries.get()
        if (wanted.isEmpty()) {
            fs.sync {
                from(archive)
                into(this@FetchArchive.into)
            }
            return
        }
        val tree = when {
            archive.name.endsWith(".7z") -> {
                val unpacked = temporaryDir.resolve("unpacked").apply { deleteRecursively() }
                exec.exec { commandLine(listOf("7z", "x", "-y", "-bso0", "-o${unpacked.path}", archive.path) + wanted.keys) }
                objects.fileTree().from(unpacked)
            }

            archive.name.endsWith(".zip") || archive.name.endsWith(".jar") -> archives.zipTree(archive)

            else -> archives.tarTree(archives.gzip(archive))
        }
        val found = mutableSetOf<String>()
        fs.sync {
            from(tree)
            // why: a tar made with `-C dir .` names its members ./name
            include { it.isDirectory || it.relativePath.pathString.removePrefix("./") in wanted }
            eachFile {
                val member = relativePath.pathString.removePrefix("./")
                found += member
                relativePath = RelativePath.parse(true, wanted.getValue(member))
            }
            includeEmptyDirs = false
            filePermissions { unix("rwxr-xr-x") }
            into(this@FetchArchive.into)
        }
        val missing = wanted.keys - found
        check(missing.isEmpty()) { "${url.get()} holds no $missing" }
    }

    private fun sha256(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(Locale.ROOT, it) }
}
