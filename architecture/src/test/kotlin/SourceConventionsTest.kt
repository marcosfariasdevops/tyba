package io.gitlab.marcosfariasdev.tyba.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How a source file is written and named, over the whole repo. */
class SourceConventionsTest {
    private val project = Konsist.scopeFromProject()
    private val testSets = Regex("""/src/(?:test|\w*Test)/""")
    private val suppression = Regex("""^\s*(?:@(?:file:)?(?:Suppress|SuppressWarnings|SuppressLint)\b|//\s*(?:noinspection|ktlint-disable)\b)""")
    private val commentOrAnnotation = Regex("""^\s*(?://|/\*|\*|@)""")

    /** The line numbers of the suppressions in [text] with no `why:` on the line or in the comments and annotations right above it. */
    private fun unexplained(text: String): List<Int> {
        val lines = text.lines()
        return lines.indices.filter { i ->
            suppression.containsMatchIn(lines[i]) &&
                "why:" !in lines[i] &&
                (i - 1 downTo 0).asSequence().map { lines[it] }.takeWhile { commentOrAnnotation.containsMatchIn(it) }.none { "why:" in it }
        }.map { it + 1 }
    }

    // why: ADR 0015 prefers a fix to a suppression, so the one that stays says what makes it right, where the next reader looks
    @Test fun everySuppressionOutsideTestsSaysWhy() {
        val files = project.files.filter { !testSets.containsMatchIn(it.path) && "/spikes/" !in it.path }
        assertTrue(files.size > 500, "found only ${files.size} files: is the source path right?")
        val found = files.flatMap { f -> unexplained(f.text).map { "${f.path.substringAfterLast("/src/")}:$it" } }
        assertTrue(found.isEmpty(), "say why in a `// why:` comment above the suppression, or fix the finding: $found")
    }

    @Test fun aReasonCountsOnlyNextToItsSuppression() {
        val source = """
            // why: the D-Bus method name
            @DBusMemberName("Close")
            @Suppress("FunctionName")
            fun Close()

            @Suppress("FunctionName") // why: the C symbol
            fun g_free()

            /**
             * why: the handler is generic
             */
            @Suppress("UNCHECKED_CAST")
            fun cast()

            // why: belongs to the line below only
            val a = 1
            @Suppress("UNCHECKED_CAST")
            val b = 2

            /** A comment without a reason. */
            @file:Suppress("DEPRECATION")
            // noinspection NewApi
            /** Mentions @Suppress("X") in prose. */
        """.trimIndent()
        assertEquals(listOf(17, 21, 22), unexplained(source))
    }

    // why: a file of a platform source set says which one in its name, so it never clashes with the common file of its package (both
    // would be the JVM class XKt) and a search or a stack trace shows the platform
    @Test fun platformFilesOfTheSharedModulesNameTheirPlatform() {
        val shared = Regex("""/(?:sharedLogic|sharedUI|ui-core|feature/[a-z]+|extension-api)/src/(androidMain|iosMain|jvmMain|jvmSharedMain|nonWebMain|skiaMain)/""")
        val files = project.files.mapNotNull { f -> shared.find(f.path)?.let { f to ".${it.groupValues[1].removeSuffix("Main")}" } }
        assertTrue(files.size > 100, "found only ${files.size} platform files: is the source path right?")
        val found = files.filter { (f, suffix) -> !f.name.endsWith(suffix) }.map { (f, suffix) -> "${f.path.substringAfterLast("/src/")} needs $suffix.kt" }
        assertTrue(found.isEmpty(), "name a platform file after its source set: $found")
    }
}
