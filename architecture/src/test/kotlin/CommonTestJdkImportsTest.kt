package io.gitlab.marcosfariasdev.tyba.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertTrue

/** ADR 0002: commonTest runs on both targets, so JDK imports and references live in platform test fixtures. */
class CommonTestJdkImportsTest {
    private val path = "core/sharedLogic/src/commonTest/kotlin/player/ControllerTest.kt"

    @Test fun commonTestImportsNoJdkApis() {
        val files = Konsist.scopeFromProject().files.filter { Regex("""(?:^|/)src/commonTest/""").containsMatchIn(it.path) }
        assertTrue(files.any { "/core/sharedLogic/" in it.path } && files.any { "/app/sharedUI/" in it.path }, "commonTest scope needs sharedLogic and sharedUI")
        assertTrue(files.none { "/jvmSharedTest/" in it.path || "/jvmTest/" in it.path || "/androidHostTest/" in it.path }, "commonTest excluded a platform set")
        val found = files.flatMap { commonTestJdkViolations(it.path, it.text) }
        assertTrue(found.isEmpty(), "Move JVM fixtures to jvmSharedTest or use common APIs: $found")
    }

    @Test fun detectorReportsImportsAliasesWildcardsTemplatesAndQualifiedReferences() {
        val source = """
            package sample
            import java.io.File
            import java.io.*
            import java.util.Locale as JvmLocale
            import javax.net.ssl.SSLSocket
            import javaish.Other
            class Sample {
                fun fixture(f: File) {
                    val path = java.io.File(f, "v.mp4")
                    val offline = classify(java.io.IOException("offline"))
                    val sep = "prefix ${'$'}{java.io.File.separator} suffix"
                    val nested = "${'$'}{"x ${'$'}{java.security.MessageDigest.getInstance("SHA-1")}"}"
                    val socket = javax.net.ssl.SSLContext.getDefault()
                    val unrelated = javaish.Other()
                }
            }
        """.trimIndent()
        val found = commonTestJdkViolations(path, source)
        assertTrue(found.any { "JDK import import java.io.File" in it }, found.toString())
        assertTrue(found.any { "JDK import import java.io.*" in it }, found.toString())
        assertTrue(found.any { "JDK import import java.util.Locale as JvmLocale" in it }, found.toString())
        assertTrue(found.any { "JDK import import javax.net.ssl.SSLSocket" in it }, found.toString())
        assertTrue(found.any { "JDK reference java.io.File" in it }, found.toString())
        assertTrue(found.any { "JDK reference java.io.IOException" in it }, found.toString())
        assertTrue(found.any { "JDK reference java.io.File.separator" in it }, found.toString())
        assertTrue(found.any { "JDK reference java.security.MessageDigest" in it }, found.toString())
        assertTrue(found.any { "JDK reference javax.net.ssl.SSLContext" in it }, found.toString())
        assertTrue(found.none { "javaish" in it || "/jvm" in it }, found.toString())
        assertTrue(found.all { it.startsWith("$path:") }, found.toString())
    }

    @Test fun detectorAllowsCommentsLiteralStackTracesAndPlatformFixtures() {
        val source = """
            package sample
            // import java.io.File and java.io.File.separator
            /* javax.net.ssl.SSLSocket */
            val trace = "java.net.UnknownHostException: r\n\tat some.Frame.call(Frame.kt:1)"
            val quoted = "literal java.io.File only"
            val label = "ok ${'$'}{"still text"}"
            val portable = listOf(2, 1).sortedBy { it }
        """.trimIndent()
        assertTrue(commonTestJdkViolations(path, source).isEmpty())
        val platform = "import java.io.File\nval f = java.io.File(\"x\")"
        for (p in listOf(
            "core/sharedLogic/src/jvmSharedTest/kotlin/book/ReadEpubTest.kt",
            "core/sharedLogic/src/jvmTest/kotlin/fuzz/ParserFuzzTest.kt",
            "app/sharedUI/src/androidHostTest/kotlin/TestHost.android.kt",
        )) {
            assertTrue(commonTestJdkViolations(p, platform).isEmpty(), p)
        }
    }
}
