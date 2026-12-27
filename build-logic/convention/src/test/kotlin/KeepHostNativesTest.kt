import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.io.path.createDirectories
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class KeepHostNativesTest {
    @TempDir
    lateinit var dir: Path

    private val entries = listOf("linux/x64/libtd.so", "linux/arm64/libtd.so", "macos/x64/libtd.dylib", "windows/x64/td.dll", "windows/x64/libz.dll", "a/Td.class")

    private fun jar(name: String): File = dir.resolve("jars").createDirectories().resolve(name).toFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { entry ->
                zip.putNextEntry(ZipEntry(entry))
                zip.closeEntry()
            }
        }
    }

    private fun keep(host: String) {
        val project = project(dir)
        KeepHostNatives(project.provider { project.layout.projectDirectory.dir("jars") }, "td", host).execute(project.tasks.register("proguard").get())
    }

    private fun names(jar: File): List<String> = ZipFile(jar).use { zip -> zip.entries().asSequence().map { it.name }.toList() }

    @Test
    fun keepsTheHostsLibrariesAndEverythingElse() {
        val jar = jar("td-1.jar")
        keep("windows/x64")
        assertEquals(listOf("windows/x64/td.dll", "windows/x64/libz.dll", "a/Td.class"), names(jar))
    }

    @Test
    fun leavesOtherJarsAlone() {
        jar("td-1.jar")
        val other = jar("other.jar")
        keep("linux/x64")
        assertEquals(entries, names(other))
    }

    @Test
    fun failsWhenTheLibraryIsNotThere() {
        jar("other.jar")
        assertFailsWith<IllegalStateException> { keep("linux/x64") }
    }
}
