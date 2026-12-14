import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** [Jmods] over file: URLs, which URI.toURL().openStream() reads like the https ones of the release. */
class JmodsTest {
    @TempDir
    lateinit var dir: Path

    private val entries = listOf("jdk-25/jmods/java.base.jmod", "jdk-25/jmods/java.desktop.jmod", "jdk-25/bin/java", "jdk-25/release")

    private fun sha256(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(Locale.ROOT, it) }

    private fun serve(archive: File, checksum: String = sha256(archive)) {
        File(archive.path + ".sha256.txt").writeText("$checksum  ${archive.name}\n")
    }

    private fun zip(name: String = "jmods.zip"): File = dir.resolve("served").createDirectories().resolve(name).toFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach {
                zip.putNextEntry(ZipEntry(it))
                zip.write("content of $it".toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun tarGz(name: String = "jmods.tar.gz"): File {
        val tree = dir.resolve("tree").createDirectories()
        entries.forEach { entry -> tree.resolve(entry).also { it.parent.createDirectories() }.writeText("content of $entry") }
        val archive = dir.resolve("served").createDirectories().resolve(name).toFile()
        val exit = ProcessBuilder("tar", "czf", archive.path, "-C", tree.toString(), ".").inheritIO().start().waitFor()
        check(exit == 0) { "tar exited with $exit" }
        return archive
    }

    private fun fetch(archive: File): Jmods {
        val task = project(dir).tasks.register("jmods", Jmods::class.java).get()
        task.url.set(archive.toURI().toString())
        task.into.set(dir.resolve("out").toFile())
        task.fetch()
        return task
    }

    private fun extracted() = dir.resolve("out").toFile().walkTopDown().filter { it.isFile }.map { it.relativeTo(dir.resolve("out").toFile()).path to it.readText() }.toList().sortedBy { it.first }

    @Test
    fun extractsOnlyTheJmodsOfAZipFlat() {
        val archive = zip().also(::serve)
        fetch(archive)
        assertEquals(
            listOf("java.base.jmod" to "content of jdk-25/jmods/java.base.jmod", "java.desktop.jmod" to "content of jdk-25/jmods/java.desktop.jmod"),
            extracted(),
        )
    }

    @Test
    fun extractsOnlyTheJmodsOfATarball() {
        val archive = tarGz().also(::serve)
        fetch(archive)
        assertEquals(listOf("java.base.jmod", "java.desktop.jmod"), extracted().map { it.first })
    }

    @Test
    fun aChecksumThatDoesNotMatchFailsAndKeepsNoArchive() {
        val archive = zip().also { serve(it, checksum = "0".repeat(64)) }
        val error = assertFailsWith<IllegalStateException> { fetch(archive) }
        assertTrue("jmods checksum mismatch" in error.message.orEmpty(), error.message)
        assertTrue("want " + "0".repeat(64) in error.message.orEmpty(), error.message)
        assertFalse(dir.resolve("out").toFile().walkTopDown().any { it.name.endsWith(".jmod") })
    }

    @Test
    fun anArchiveAlreadyInTheTaskDirectoryIsNotDownloadedAgain() {
        val archive = zip()
        // why: no .sha256.txt is served, so reading it would fail: the task must take the archive it holds, checked against the
        // checksum it recorded when it downloaded it
        val project = project(dir)
        val task = project.tasks.register("jmods", Jmods::class.java).get()
        archive.copyTo(task.temporaryDir.resolve(archive.name))
        task.temporaryDir.resolve(archive.name + ".sha256").writeText(sha256(archive))
        task.url.set(dir.resolve("gone/" + archive.name).toUri().toString())
        task.into.set(dir.resolve("out").toFile())
        task.fetch()
        assertEquals(listOf("java.base.jmod", "java.desktop.jmod"), extracted().map { it.first })
    }

    @Test
    fun aCachedArchiveThatNoLongerMatchesItsRecordedChecksumIsDownloadedAgain() {
        val archive = zip().also(::serve)
        val task = project(dir).tasks.register("jmods", Jmods::class.java).get()
        task.temporaryDir.resolve(archive.name).writeText("damaged")
        task.temporaryDir.resolve(archive.name + ".sha256").writeText(sha256(archive))
        task.url.set(archive.toURI().toString())
        task.into.set(dir.resolve("out").toFile())
        task.fetch()
        assertEquals(listOf("java.base.jmod", "java.desktop.jmod"), extracted().map { it.first })
    }
}
