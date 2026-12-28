import org.junit.jupiter.api.Assumptions.assumeTrue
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
import kotlin.test.assertTrue

/** [FetchArchive] over file: URLs, which URI.toURL().openStream() reads like the https ones of a release. */
class FetchArchiveTest {
    @TempDir
    lateinit var dir: Path

    private val members = listOf("libmpv-2.dll", "include/mpv/client.h", "wireproxy.exe", "LICENSE")

    private fun sha256(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(Locale.ROOT, it) }

    private fun served(name: String) = dir.resolve("served").createDirectories().resolve(name).toFile()

    private fun tree(): Path {
        val tree = dir.resolve("tree").createDirectories()
        members.forEach { member -> tree.resolve(member).also { it.parent.createDirectories() }.writeText("content of $member") }
        return tree
    }

    private fun zip(name: String = "natives.zip"): File = served(name).also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            members.forEach {
                zip.putNextEntry(ZipEntry(it))
                zip.write("content of $it".toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun run(vararg command: String) {
        val exit = ProcessBuilder(*command).inheritIO().start().waitFor()
        check(exit == 0) { "${command.first()} exited with $exit" }
    }

    private fun tarGz(): File = served("natives.tar.gz").also { run("tar", "czf", it.path, "-C", tree().toString(), ".") }

    private fun sevenZip(): File = served("natives.7z").also { run("7z", "a", "-bso0", it.path, tree().toString() + "/*") }

    private fun task(archive: File, sha: String = sha256(archive), entries: Map<String, String> = mapOf("libmpv-2.dll" to "mpv-2.dll")): FetchArchive {
        val task = project(dir).tasks.register("fetch", FetchArchive::class.java).get()
        task.url.set(archive.toURI().toString())
        task.sha256.set(sha)
        task.entries.set(entries)
        task.into.set(dir.resolve("out").toFile())
        return task
    }

    private fun extracted() = dir.resolve("out").toFile().walkTopDown().filter { it.isFile }.map { it.relativeTo(dir.resolve("out").toFile()).path to it.readText() }.toList().sortedBy { it.first }

    @Test
    fun extractsOnlyTheNamedMembersOfATarballUnderTheirNewNames() {
        task(tarGz(), entries = mapOf("libmpv-2.dll" to "mpv-2.dll", "wireproxy.exe" to "wireproxy.exe")).fetch()
        assertEquals(listOf("mpv-2.dll" to "content of libmpv-2.dll", "wireproxy.exe" to "content of wireproxy.exe"), extracted())
    }

    @Test
    fun extractsOnlyTheNamedMembersOfAZip() {
        task(zip()).fetch()
        assertEquals(listOf("mpv-2.dll" to "content of libmpv-2.dll"), extracted())
    }

    @Test
    fun readsANugetPackageAsAZip() {
        task(zip("natives.1.0.nupkg")).fetch()
        assertEquals(listOf("mpv-2.dll" to "content of libmpv-2.dll"), extracted())
    }

    @Test
    fun extractsOnlyTheNamedMembersOfA7zArchive() {
        // why: a .7z is unpacked by the 7z command, which a runner without p7zip does not have
        assumeTrue(runCatching { ProcessBuilder("7z").start().waitFor() }.isSuccess, "7z is not installed")
        task(sevenZip()).fetch()
        assertEquals(listOf("mpv-2.dll" to "content of libmpv-2.dll"), extracted())
    }

    @Test
    fun anExtractedFileIsExecutable() {
        task(tarGz(), entries = mapOf("wireproxy.exe" to "wireproxy")).fetch()
        assertTrue(dir.resolve("out/wireproxy").toFile().canExecute())
    }

    @Test
    fun aChecksumThatDoesNotMatchFailsAndExtractsNothing() {
        val error = assertFailsWith<IllegalStateException> { task(tarGz(), sha = "0".repeat(64)).fetch() }
        assertTrue("checksum mismatch" in error.message.orEmpty(), error.message)
        assertEquals(emptyList(), extracted())
    }

    @Test
    fun aMemberTheArchiveDoesNotHoldFails() {
        val error = assertFailsWith<IllegalStateException> { task(tarGz(), entries = mapOf("mpv.dll" to "mpv-2.dll")).fetch() }
        assertTrue("mpv.dll" in error.message.orEmpty(), error.message)
    }

    @Test
    fun aFileNameWithFoldersPutsTheMemberInThem() {
        task(tarGz(), entries = mapOf("wireproxy.exe" to "arm64-v8a/libwireproxy.so")).fetch()
        assertEquals(listOf("arm64-v8a/libwireproxy.so" to "content of wireproxy.exe"), extracted())
        assertTrue(dir.resolve("out/arm64-v8a/libwireproxy.so").toFile().canExecute())
    }

    @Test
    fun aCachedArchiveThatNoLongerMatchesItsChecksumIsDownloadedAgain() {
        val archive = tarGz()
        val task = task(archive)
        task.temporaryDir.resolve(archive.name).writeText("damaged")
        task.fetch()
        assertEquals(listOf("mpv-2.dll" to "content of libmpv-2.dll"), extracted())
    }

    @Test
    fun anArchiveAlreadyInTheTaskDirectoryIsNotDownloadedAgain() {
        val archive = tarGz()
        val task = task(archive)
        archive.copyTo(task.temporaryDir.resolve(archive.name))
        task.url.set(dir.resolve("gone/" + archive.name).toUri().toString())
        task.fetch()
        assertEquals(listOf("mpv-2.dll" to "content of libmpv-2.dll"), extracted())
    }
}
