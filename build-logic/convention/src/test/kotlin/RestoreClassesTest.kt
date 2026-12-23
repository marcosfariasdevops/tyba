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

class RestoreClassesTest {
    @TempDir
    lateinit var dir: Path

    private fun jar(folder: String, name: String, entries: Map<String, String>): File = dir.resolve(folder).createDirectories().resolve(name).toFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (entry, content) ->
                zip.putNextEntry(ZipEntry(entry))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun restore(vararg read: File) {
        val project = project(dir)
        val task = project.tasks.register("proguard") { inputs.files(*read) }.get()
        RestoreClasses(project.provider { project.layout.projectDirectory.dir("out") }, "app/").execute(task)
    }

    private fun contents(jar: File): Map<String, String> = ZipFile(jar).use { zip -> zip.entries().asSequence().associate { it.name to zip.getInputStream(it).readBytes().decodeToString() } }

    @Test
    fun putsTheAppsClassesBackAndLeavesTheRestAsProGuardWroteIt() {
        val read = jar("in", "ui.jar", mapOf("app/Feed.class" to "compiled", "app/Gone.class" to "compiled", "lib/A.class" to "compiled", "app/text.txt" to "compiled"))
        val written = jar("out", "ui-1234.jar", mapOf("app/Feed.class" to "shrunk", "lib/A.class" to "shrunk", "app/text.txt" to "shrunk"))
        val library = jar("out", "lib.jar", mapOf("lib/B.class" to "shrunk"))
        restore(read)
        assertEquals(mapOf("app/Feed.class" to "compiled", "lib/A.class" to "shrunk", "app/text.txt" to "shrunk"), contents(written))
        assertEquals(mapOf("lib/B.class" to "shrunk"), contents(library))
        assertEquals(listOf("lib.jar", "ui-1234.jar"), dir.resolve("out").toFile().list()!!.sorted())
    }

    @Test
    fun failsWhenNoClassIsPutBack() {
        val read = jar("in", "ui.jar", mapOf("moved/Feed.class" to "compiled"))
        jar("out", "ui.jar", mapOf("moved/Feed.class" to "shrunk"))
        assertFailsWith<IllegalStateException> { restore(read) }
    }

    @Test
    fun failsForAClassThatNoJarHeld() {
        val read = jar("in", "ui.jar", mapOf("app/Feed.class" to "compiled"))
        jar("out", "ui.jar", mapOf("app/Other.class" to "shrunk"))
        assertFailsWith<IllegalArgumentException> { restore(read) }
    }
}
