package io.gitlab.marcosfariasdev.tyba.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** ADR 0002 keeps platform APIs in platform source sets, including jvmSharedMain. */
class CommonMainJdkImportsTest {
    private val forbiddenPackages = listOf("java", "javax", "okhttp3", "org.bouncycastle", "com.google.zxing", "kotlin.jvm")

    // why: skiaMain and nonWebMain also compile for iOS, which only a build with -Pios does (#1625)
    private val neutralSets = listOf("/src/commonMain/", "/src/nonWebMain/", "/src/skiaMain/")
    private val allowedKotlinJvm = setOf("kotlin.jvm.JvmInline")

    // why: comments and strings may name a JVM type without using it; strings include raw strings and char literals
    private val commentsAndStrings = Regex(""""{3}[\s\S]*?"{3}|"(?:\\.|[^"\\\n])*"|'(?:\\.|[^'\\\n])'|/\*[\s\S]*?\*/|//[^\n]*""")

    private val forbiddenReferences = listOf(
        Regex("""(?<![A-Za-z0-9_])(?:java|javax)\.[A-Za-z_]""") to "fully qualified java/javax reference",
        Regex("""(?<![A-Za-z0-9_])kotlin\.jvm\.(?!JvmInline\b)[A-Za-z_]""") to "fully qualified kotlin.jvm reference",
        Regex("""(?<![A-Za-z0-9_])System\s*(?:\.|::)\s*(?:currentTimeMillis|nanoTime|getProperty)\b""") to "JVM System call",
        Regex("""(?<![A-Za-z0-9_])Runtime\s*\.\s*getRuntime\b""") to "JVM Runtime call",
        Regex("""(?<![A-Za-z0-9_])Character\s*(?:\.|::)""") to "JVM Character call",
        Regex("""(?<![A-Za-z0-9_])removeEldestEntry\b""") to "JVM LinkedHashMap.removeEldestEntry",
        Regex("""\.\s*javaClass\b""") to "JVM javaClass",
        Regex("""::\s*class\s*\.\s*java\b""") to "JVM ::class.java",
        Regex("""(?<![A-Za-z0-9_])Charsets\s*\.\s*""") to "JVM Charsets",
        Regex("""(?<![A-Za-z0-9_])platformLocale\b""") to "platformLocale",
        Regex("""(?<![A-Za-z0-9_])(?:StackOverflowError|SecurityException)\b""") to "JVM exception type",
        Regex("""(?<![A-Za-z0-9_])synchronized\s*\(""") to "JVM synchronized",
        Regex("""@(?:[A-Za-z_]+:)?Synchronized\b""") to "JVM @Synchronized",
    )

    @Test fun commonMainImportsNoJvmApis() {
        val files = Konsist.scopeFromProject().files.filter { f -> neutralSets.any { it in f.path } }
        assertTrue(files.isNotEmpty(), "no platform-neutral files found: is the project root right?")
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
            // why: Dispatchers.IO is a member only on the JVM; the import finds the common one (#1625)
            if ("kotlinx.coroutines.IO" !in imports && Regex("""(?<![A-Za-z0-9_])Dispatchers\s*\.\s*IO\b""").containsMatchIn(code)) {
                violations += "${file.path}: Dispatchers.IO without import kotlinx.coroutines.IO"
            }
            violations
        }
        assertTrue(found.isEmpty(), "Move these JVM APIs behind a platform interface or expect/actual: $found")
    }

    // why: room-runtime, sqlite-bundled and quickjs-kt have no web artifact, and Okio has no gzip or zip there, so the code over them is in
    // nonWebMain (ADR 0002). room-common has one, and shares its package with room-runtime, so its annotations are named here
    private val roomCommon = setOf(
        "ColumnInfo", "Dao", "Delete", "Embedded", "Entity", "ForeignKey", "Index", "Insert", "OnConflictStrategy",
        "PrimaryKey", "Query", "Transaction", "TypeConverter", "Update", "Upsert",
    )
    private val webless = Regex(
        """(?<![\w.])(?:androidx\.room\.(?!(?:${roomCommon.joinToString("|")})\b)|androidx\.sqlite\.|com\.dokar\.quickjs\.|okio\.(?:GzipSource|GzipSink|gzip|openZip)\b)[\w.*]*""",
    )

    private fun weblessIn(text: String) = webless.findAll(commentsAndStrings.replace(text, " ")).map { it.value }.toList()

    @Test fun commonMainUsesNoLibraryWithoutAWebArtifact() {
        // why: :testing builds its fakes over the real database for the tests of every target and ships in no app
        val files = Konsist.scopeFromProject().files.filter { "/src/commonMain/" in it.path && "/testing/src/" !in it.path }
        assertTrue(files.size > 500, "found only ${files.size} commonMain files: is the project root right?")
        val found = files.flatMap { f -> weblessIn(f.text).map { "${f.path}: $it" } }
        assertTrue(found.isEmpty(), "Move the code over these to nonWebMain, behind an interface commonMain keeps: $found")
    }

    @Test fun weblessDetectorTellsRoomCommonFromRoomRuntime() {
        val source = """
            package sample
            import androidx.room.Dao
            import androidx.room.Index as RoomIndex
            import androidx.room.RoomDatabase
            import androidx.room.migration.Migration
            import androidx.room.*
            import androidx.sqlite.SQLiteConnection
            import com.dokar.quickjs.QuickJs
            import okio.GzipSource
            import okio.Path
            import okio.openZip
            // androidx.room.RoomDatabase
            @androidx.room.Entity class Row
            fun run(db: androidx.room.RoomDatabase) = Unit
        """.trimIndent()
        val expected = listOf(
            "androidx.room.RoomDatabase",
            "androidx.room.migration.Migration",
            "androidx.room.*",
            "androidx.sqlite.SQLiteConnection",
            "com.dokar.quickjs.QuickJs",
            "okio.GzipSource",
            "okio.openZip",
            "androidx.room.RoomDatabase",
        )
        assertEquals(expected, weblessIn(source))
    }

    @Test fun commonMainUsesNoJvmOnlyCollectionCalls() {
        val files = Konsist.scopeFromProject().files.filter { f -> neutralSets.any { it in f.path } }
        assertTrue(files.isNotEmpty(), "no platform-neutral files found: is the project root right?")
        val found = files.flatMap { jvmCollectionCallViolations(it.path, it.text) }
        assertTrue(found.isEmpty(), "Use common Kotlin collections in commonMain: $found")
    }

    @Test fun jvmCollectionCallDetectorCoversAliasesMultilineCallsAndPortableCode() {
        val path = "core/sharedLogic/src/commonMain/kotlin/Sample.kt"
        val positive = """
            package sample
            import kotlin.collections.sortedMapOf as sortedAlias
            import kotlin.collections.toSortedMap as toSortedAlias
            fun sample(list: List<Int>, map: MutableMap<String, Int>) {
                val a = sortedMapOf<Int, String>()
                val b = sortedMapOf<Int,
                    String>(1 to "one")
                val c = sortedAlias<Int, String>()
                val h = sortedMapOf<String, List<Int>>()
                val i = sortedMapOf<String, () -> Unit>()
                val j = sortedAlias<String, Map<String, List<Int>>>()
                val d = list.toSortedMap()
                val e = list
                    .toSortedMap(compareBy { it })
                val f = list.toSortedAlias()
                val k = map.toSortedMap<String, List<Int>>()
                val l = list.toSortedMap { a, b -> a.compareTo(b) }
                map.putIfAbsent("k", 1)
                map
                    .putIfAbsent("x", 2)
                val g = kotlin.collections.sortedMapOf<Int, String>()
            }
        """.trimIndent()
        val found = jvmCollectionCallViolations(path, positive)
        assertEquals(14, found.size, found.joinToString("\n"))
        assertTrue(found.all { Regex("""core/sharedLogic/src/commonMain/kotlin/Sample\.kt:\d+: """).containsMatchIn(it) }, found.toString())
        assertEquals(6, found.count { ": JVM sortedMapOf call" in it }, found.toString())
        assertEquals(5, found.count { ": JVM toSortedMap call" in it }, found.toString())
        assertEquals(2, found.count { ": JVM Map.putIfAbsent call" in it }, found.toString())
        assertEquals(1, found.count { ": fully qualified JVM sortedMapOf call" in it }, found.toString())

        val negative = """
            package sample
            // sortedMapOf<Int, String>() and map.putIfAbsent("a", 1)
            /* map.toSortedMap() and map.putIfAbsent("b", 2) */
            val text = "sortedMapOf<Int, String>() and map.putIfAbsent(1, 2) and x.toSortedMap()"
            val template = "value ${'$'}{"sortedMapOf<Int, String>()"}"
            fun sortedMapOf(value: Int) = value
            val own = sortedMapOf(1)
            class Box {
                fun putIfAbsent(key: String, value: Int) = value
                fun toSortedMap(): List<Int> = emptyList()
            }
            fun portable(t: String, box: Box) {
                val sorted = t.toList().sortedBy { it }
                val got = mapOf("a" to 1).getOrPut("b") { 2 }
                box.putIfAbsent("x", 1)
                box.toSortedMap()
                box.sortedMapOf()
            }
        """.trimIndent()
        assertEquals(emptyList(), jvmCollectionCallViolations(path, negative))
    }
}
