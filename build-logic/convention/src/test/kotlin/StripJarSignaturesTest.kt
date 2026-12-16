import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.io.path.createDirectories
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class StripJarSignaturesTest {
    @TempDir
    lateinit var dir: Path

    private fun jar(name: String, vararg entries: String): File = dir.resolve("jars").createDirectories().resolve(name).toFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { entry ->
                zip.putNextEntry(ZipEntry(entry))
                zip.write("content of $entry".toByteArray())
                zip.closeEntry()
            }
        }
    }

    private fun strip() {
        val project = project(dir)
        StripJarSignatures(project.provider { project.layout.projectDirectory.dir("jars") }).execute(project.tasks.register("proguard").get())
    }

    private fun names(jar: File): List<String> = ZipFile(jar).use { zip -> zip.entries().asSequence().map { it.name }.toList() }

    @Test
    fun removesTheSignatureFilesOfEverySchemeAndKeepsTheRest() {
        val signed = jar(
            "bcprov.jar",
            "META-INF/MANIFEST.MF",
            "META-INF/BC1024KE.SF",
            "META-INF/BC1024KE.RSA",
            "META-INF/OTHER.DSA",
            "META-INF/OTHER.EC",
            "org/bouncycastle/Provider.class",
        )
        strip()
        assertEquals(listOf("META-INF/MANIFEST.MF", "org/bouncycastle/Provider.class"), names(signed))
    }

    @Test
    fun keepsTheContentOfTheEntriesItKeeps() {
        val signed = jar("a.jar", "META-INF/A.SF", "a/B.class")
        strip()
        ZipFile(signed).use { zip ->
            assertEquals("content of a/B.class", zip.getInputStream(zip.getEntry("a/B.class")).readBytes().decodeToString())
        }
    }

    @Test
    fun leavesFilesThatOnlyLookLikeSignaturesAlone() {
        val jar = jar("a.jar", "META-INF/services/x.SF", "META-INF/A.SFX", "META-INF/A.sf", "docs/A.RSA")
        val before = jar.readBytes()
        strip()
        assertContentEquals(before, jar.readBytes())
    }

    @Test
    fun leavesAJarWithoutSignaturesByteForByte() {
        val jar = jar("plain.jar", "META-INF/MANIFEST.MF", "a/B.class")
        val before = jar.readBytes()
        strip()
        assertContentEquals(before, jar.readBytes())
    }

    @Test
    fun ignoresFilesThatAreNotJarsAndLeavesNoTemporaryFile() {
        val text = dir.resolve("jars").createDirectories().resolve("notes.SF").toFile().apply { writeText("x") }
        jar("a.jar", "META-INF/A.SF", "a/B.class")
        strip()
        assertEquals("x", text.readText())
        assertEquals(listOf("a.jar", "notes.SF"), dir.resolve("jars").toFile().list()!!.sorted())
    }
}
