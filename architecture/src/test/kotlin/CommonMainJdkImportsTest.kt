package io.gitlab.marcosfariasdev.tyba.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertTrue

/** ADR 0002 keeps platform APIs in platform source sets, including jvmSharedMain. */
class CommonMainJdkImportsTest {
    private val forbiddenPackages = listOf("java", "javax", "okhttp3", "org.bouncycastle", "com.google.zxing", "kotlin.jvm")
    private val allowedKotlinJvm = setOf("kotlin.jvm.JvmInline")

    // why: comments and strings may name a JVM type without using it; strings include raw strings and char literals
    private val commentsAndStrings = Regex(""""{3}[\s\S]*?"{3}|"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])'|/\*[\s\S]*?\*/|//[^\n]*""")

    private val forbiddenReferences = listOf(
        Regex("""(?<![A-Za-z0-9_])(?:java|javax)\.[A-Za-z_]""") to "fully qualified java/javax reference",
        Regex("""(?<![A-Za-z0-9_])kotlin\.jvm\.(?!JvmInline\b)[A-Za-z_]""") to "fully qualified kotlin.jvm reference",
        Regex("""(?<![A-Za-z0-9_])System\s*\.\s*(?:currentTimeMillis|nanoTime|getProperty)\b""") to "JVM System call",
        Regex("""(?<![A-Za-z0-9_])Runtime\s*\.\s*getRuntime\b""") to "JVM Runtime call",
        Regex("""\.\s*javaClass\b""") to "JVM javaClass",
        Regex("""::\s*class\s*\.\s*java\b""") to "JVM ::class.java",
        Regex("""(?<![A-Za-z0-9_])Charsets\s*\.\s*""") to "JVM Charsets",
        Regex("""(?<![A-Za-z0-9_])platformLocale\b""") to "platformLocale",
        Regex("""(?<![A-Za-z0-9_])(?:StackOverflowError|SecurityException)\b""") to "JVM exception type",
        Regex("""(?<![A-Za-z0-9_])synchronized\s*\(""") to "JVM synchronized",
        Regex("""@(?:[A-Za-z_]+:)?Synchronized\b""") to "JVM @Synchronized",
    )

    @Test fun commonMainImportsNoJvmApis() {
        val files = Konsist.scopeFromProject().files.filter { "/src/commonMain/" in it.path }
        assertTrue(files.isNotEmpty(), "no commonMain files found: is the project root right?")
        val found = files.flatMap { file ->
            val imports = file.imports.map { it.name }
            val violations = mutableListOf<String>()
            imports.filter { name ->
                forbiddenPackages.any { pkg -> name == pkg || name.startsWith("$pkg.") } && name !in allowedKotlinJvm
            }.forEach { violations += "${file.path}: import $it" }
            val code = commentsAndStrings.replace(file.text, " ")
                .lines()
                .filterNot { it.trimStart().startsWith("import ") }
                .joinToString("\n")
            forbiddenReferences.forEach { (regex, label) ->
                regex.findAll(code).forEach { match -> violations += "${file.path}: $label (${match.value})" }
            }
            if (!imports.any { it == "kotlin.concurrent.Volatile" } &&
                Regex("""(?<![A-Za-z0-9_.])@Volatile\b""").containsMatchIn(code)
            ) {
                violations += "${file.path}: @Volatile without import kotlin.concurrent.Volatile"
            }
            violations
        }
        assertTrue(found.isEmpty(), "Move these JVM APIs behind a platform interface or expect/actual: $found")
    }
}
