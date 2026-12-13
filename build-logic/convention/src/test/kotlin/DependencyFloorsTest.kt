import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DependencyFloorsTest {
    @Test
    fun givesEachLineTheLastCommentAboveIt() {
        val floors = parseDependencyFloors(
            """
            # first reason
            com.google.guava:guava:33.7.2-jre
            org.bouncycastle:bcprov-jdk18on:1.87
            # second reason
            org.freemarker:freemarker:2.3.35
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                DependencyFloor("com.google.guava:guava", "33.7.2-jre", "first reason"),
                DependencyFloor("org.bouncycastle:bcprov-jdk18on", "1.87", "first reason"),
                DependencyFloor("org.freemarker:freemarker", "2.3.35", "second reason"),
            ),
            floors,
        )
    }

    @Test
    fun splitsTheVersionAtTheLastColon() {
        val floor = parseDependencyFloors("g:a:1.0").single()
        assertEquals("g:a", floor.module)
        assertEquals("1.0", floor.version)
    }

    @Test
    fun aLineBeforeAnyCommentHasNoReason() {
        assertEquals("", parseDependencyFloors("g:a:1\n# later\ng:b:2").first().reason)
    }

    @Test
    fun ignoresBlankLinesAndTrimsWhitespace() {
        val floors = parseDependencyFloors("\n  #   spaced reason  \n\n  g:a:1.0  \n\t\n")
        assertEquals(listOf(DependencyFloor("g:a", "1.0", "spaced reason")), floors)
    }

    @Test
    fun readsWindowsLineEndings() {
        assertEquals(listOf(DependencyFloor("g:a", "1", "why")), parseDependencyFloors("# why\r\ng:a:1\r\n"))
    }

    @Test
    fun aCommentOnlyFileHasNoFloors() {
        assertEquals(emptyList(), parseDependencyFloors("# nothing yet\n"))
        assertEquals(emptyList(), parseDependencyFloors(""))
    }

    @Test
    fun theFloorsFileOfTheRepositoryIsWellFormed() {
        val floors = parseDependencyFloors(repositoryRoot().resolve("gradle/dependency-floors.txt").readText())
        assertTrue(floors.isNotEmpty())
        floors.forEach {
            assertEquals(2, it.module.count { c -> c == ':' } + 1, "group:name expected in ${it.module}")
            assertTrue(it.version.isNotEmpty() && it.version.first().isDigit(), "${it.module} has version '${it.version}'")
            assertTrue(it.reason.isNotEmpty(), "${it.module} has no comment above it, so its because would be empty")
        }
    }
}
