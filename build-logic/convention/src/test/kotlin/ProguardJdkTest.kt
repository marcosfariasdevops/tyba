import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.readText
import kotlin.test.assertEquals

class ProguardJdkTest {
    @TempDir
    lateinit var dir: Path

    private fun write(jmods: Path): String {
        val task = project(dir).tasks.register("proguardJdk", ProguardJdk::class.java).get()
        task.jmods.set(jmods.toFile())
        task.out.set(dir.resolve("out/jdk.pro").toFile())
        task.out.get().asFile.parentFile.mkdirs()
        task.write()
        return task.out.get().asFile.toPath().readText()
    }

    @Test
    fun namesEachJmodByAbsolutePathInSortedOrder() {
        val jmods = dir.resolve("jmods").createDirectories()
        listOf("java.desktop.jmod", "java.base.jmod", "jdk.unsupported.jmod").forEach { jmods.resolve(it).createFile() }
        val want = listOf("java.base.jmod", "java.desktop.jmod", "jdk.unsupported.jmod")
            .joinToString("\n", postfix = "\n") { "-libraryjars '${jmods.resolve(it).toAbsolutePath()}'(!**.jar;!module-info.class)" }
        assertEquals(want, write(jmods))
    }

    @Test
    fun skipsFilesThatAreNotJmods() {
        val jmods = dir.resolve("jmods").createDirectories()
        listOf("java.base.jmod", "README.txt", "java.base.jmod.sha256").forEach { jmods.resolve(it).createFile() }
        assertEquals("-libraryjars '${jmods.resolve("java.base.jmod").toAbsolutePath()}'(!**.jar;!module-info.class)\n", write(jmods))
    }

    @Test
    fun anEmptyDirectoryWritesOneBlankLine() {
        assertEquals("\n", write(dir.resolve("jmods").createDirectories()))
    }
}
