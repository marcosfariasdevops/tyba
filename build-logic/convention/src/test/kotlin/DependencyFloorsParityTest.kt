import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The root build script's buildscript block cannot call build-logic, so it holds a copy of [parseDependencyFloors] (#758). This runs that
 * copy, cut out of the real root build.gradle.kts, in a build of its own through TestKit and compares what it reads with the parser's.
 */
class DependencyFloorsParityTest {
    @TempDir
    lateinit var dir: Path

    /** From the copy's first line to the line before the `dependencies` block that uses it. */
    private fun copiedParser(): String {
        val lines = repositoryRoot().resolve("build.gradle.kts").readLines()
        val from = lines.indexOfFirst { it.trim() == "var reason = \"\"" }
        check(from >= 0) { "build.gradle.kts has no 'var reason = \"\"' line: update this test with the copy of the parser" }
        val to = lines.drop(from).indexOfFirst { it.trim() == "dependencies {" }
        check(to >= 0) { "build.gradle.kts has no 'dependencies {' block after the copy of the parser" }
        return lines.subList(from, from + to).joinToString("\n")
    }

    /** What the copy reads from [text]: each line's text with its reason. */
    private fun readByTheCopy(text: String): List<Pair<String, String>> {
        dir.createDirectories()
        dir.resolve("settings.gradle.kts").writeText("rootProject.name = \"parity\"\n")
        dir.resolve("gradle").createDirectories().resolve("dependency-floors.txt").writeText(text)
        val dollar = '$'
        dir.resolve("build.gradle.kts").writeText(
            copiedParser() + "\n" + """
            tasks.register("floors") {
                doLast { floors.forEach { (line, why) -> println("FLOOR\t${dollar}line\t${dollar}why") } }
            }
            """.trimIndent(),
        )
        val output = GradleRunner.create()
            // why: the installation that runs this test, so TestKit downloads no distribution and the build can run offline
            .withGradleInstallation(File(checkNotNull(System.getProperty("tyba.gradleHome"))))
            .withProjectDir(dir.toFile())
            .withArguments("floors", "--quiet", "--offline")
            .build().output
        return output.lines().filter { it.startsWith("FLOOR\t") }.map { it.split('\t', limit = 3).let { (_, line, why) -> line to why } }
    }

    private fun readByTheParser(text: String) = parseDependencyFloors(text).map { "${it.module}:${it.version}" to it.reason }

    @Test
    fun bothReadTheRealFloorsFileTheSameWay() {
        val text = repositoryRoot().resolve("gradle/dependency-floors.txt").readText()
        val copy = readByTheCopy(text)
        assertTrue(copy.isNotEmpty())
        assertEquals(readByTheParser(text), copy)
    }

    @Test
    fun bothReadEdgeCasesTheSameWay() {
        val text = "g:before:1\n#   spaced reason  \n\n  g:a:1.0-jre  \n\t\n# second\r\ng:b:2\r\ng:c:3\n# trailing comment\n"
        val copy = readByTheCopy(text)
        assertEquals(listOf("g:before:1" to "", "g:a:1.0-jre" to "spaced reason", "g:b:2" to "second", "g:c:3" to "second"), copy)
        assertEquals(readByTheParser(text), copy)
    }
}
