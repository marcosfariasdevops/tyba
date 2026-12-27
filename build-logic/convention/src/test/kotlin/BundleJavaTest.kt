import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BundleJavaTest {
    @TempDir
    lateinit var dir: Path

    private fun jdk(vararg commands: String): File = dir.resolve("jdk").also { home ->
        val bin = home.resolve("bin").createDirectories()
        commands.forEach { name -> bin.resolve(name).toFile().apply { writeText("the $name of the JDK") }.setExecutable(true) }
    }.toFile()

    private fun bundle(jdk: File) {
        val project = project(dir)
        val runtime = project.provider { project.layout.projectDirectory.dir("runtime") }
        BundleJava(project.provider { jdk.path }, runtime).execute(project.tasks.register("createRuntimeImage").get())
    }

    private fun bin(): File = dir.resolve("runtime/bin").toFile()

    @Test
    fun putsOnlyTheJavaCommandInARuntimeWithNoBinFolder() {
        dir.resolve("runtime").createDirectories()
        bundle(jdk("java", "keytool", "jar"))
        assertEquals(listOf("java"), bin().list()!!.toList())
        assertEquals("the java of the JDK", bin().resolve("java").readText())
        assertTrue(bin().resolve("java").canExecute())
    }

    @Test
    fun putsTheWindowsCommandBesideTheLibraries() {
        dir.resolve("runtime/bin").createDirectories().resolve("jli.dll").toFile().writeText("jli")
        bundle(jdk("java.exe", "keytool.exe"))
        assertEquals(listOf("java.exe", "jli.dll"), bin().list()!!.sorted())
    }

    @Test
    fun replacesTheCommandOfAnEarlierRun() {
        dir.resolve("runtime/bin").createDirectories().resolve("java").toFile().writeText("an older java")
        bundle(jdk("java"))
        assertEquals("the java of the JDK", bin().resolve("java").readText())
    }

    @Test
    fun failsWhenTheJdkHasNoJavaCommand() {
        dir.resolve("runtime").createDirectories()
        val error = assertFailsWith<IllegalStateException> { bundle(jdk("keytool")) }
        assertTrue("no java command" in error.message.orEmpty(), error.message)
    }
}
