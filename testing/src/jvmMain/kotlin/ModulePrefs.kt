package io.gitlab.marcosfariasdev.tyba.core.library

import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Core's AllPrefs cannot name a Pref declared in another module, so each module lists its own here by name.
 * Checks that [prefs] names every Pref declared under [sources], that each round-trips, and that device prefs
 * stay out of exported and restored backups.
 */
public suspend fun checkModulePrefs(prefs: Map<String, Pref<*>>, sources: File) {
    val declared = Regex("""^(?:public |internal |private )?val (\w+)\b[^=]*=\s*(?:[\w.]+\.)?(?:Pref|boolPref|stringPref|optionalStringPref|enumPref)\(""")
    val found = sources.walk().filter { it.extension == "kt" }.flatMap { it.readLines() }
        .mapNotNull { declared.find(it.trim())?.groupValues?.get(1) }.toSet()
    assertTrue(found.isNotEmpty(), "no Pref found under $sources")
    assertEquals(found, prefs.keys, "Prefs declared under $sources")

    val a = testLibrary()
    for (p in prefs.values) {
        @Suppress("UNCHECKED_CAST") val any = p as Pref<Any?>
        val v = sample(p)
        a.set(any, v)
        assertEquals(v, a.prefValue(any), p.key)
    }
    val bytes = a.exportBackup()
    val text = GZIPInputStream(bytes.inputStream()).use { it.readBytes().decodeToString() }
    val b = testLibrary()
    b.restoreBackup(bytes)
    for (p in prefs.values) {
        assertEquals(p.scope == PrefScope.SYNCED, "\"${p.key}\"" in text, p.key)
        @Suppress("UNCHECKED_CAST") val restored = b.prefValue(p as Pref<Any?>)
        assertEquals(if (p.scope == PrefScope.DEVICE) p.default else sample(p), restored, p.key)
    }
}

private fun sample(p: Pref<*>): Any = when (val d = p.default) {
    null -> "x"
    is Boolean -> !d
    is Enum<*> -> d.declaringJavaClass.enumConstants.first { it != d }
    is String -> d + "x"
    else -> error("${p.key}: add a sample for ${d::class}")
}
