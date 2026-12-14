package io.gitlab.marcosfariasdev.tyba.sharedlogic.reader

import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SettingsDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WorkReaderPrefs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.effectiveReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The per-work reader settings (docs/reader.md): what a work reads with, its own values over Settings > Reader, and dropping them.
 */
public class WorkReaderSettings internal constructor(private val settings: SettingsDao, private val prefs: PrefStore) {
    /** The work's value of [default], else [default] itself, following both as they change. */
    public fun <T : Any> setting(default: Pref<T>, source: String, seriesId: String): Flow<T> = combine(prefs.pref(workReaderPref(default, source, seriesId)), prefs.pref(default)) { work, global -> work ?: global }

    /** The mode to read the work in, following the per-work pick and the global default as they change. */
    public fun readingMode(source: String, seriesId: String, sourceHint: ReadingMode?): Flow<ReadingMode> = combine(prefs.pref(workReadingModePref(source, seriesId)), prefs.pref(ReadingModePref)) { work, global -> effectiveReadingMode(work, sourceHint, global) }

    /** Whether the work holds a value of its own for any reader setting, the mode included. */
    public fun overridden(source: String, seriesId: String): Flow<Boolean> = combine(workKeys(source, seriesId).map { settings.observe(it) }) { values -> values.any { it != null } }

    /** Drops every value the work holds, the mode included, so it follows Settings > Reader again. */
    public suspend fun reset(source: String, seriesId: String) {
        workKeys(source, seriesId).forEach { settings.delete(it) }
    }

    private fun workKeys(source: String, seriesId: String) = listOf(workReadingModePref(source, seriesId).key) + WorkReaderPrefs.map { workKey(it, source, seriesId) }
}

/** The reader's settings ([WorkReaderSettings]). */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test libraries
// (`testLibrary`) each build a graph that is never closed, so a shared module handed one test's instances to the next
public val readerModule: Module get() = module {
    single { WorkReaderSettings(get(), get()) }
}
