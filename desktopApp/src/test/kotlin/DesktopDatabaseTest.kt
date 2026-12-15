package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookCustomFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DatabaseFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okio.Path
import okio.Path.Companion.toOkioPath
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.nio.file.Files
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The desktop graph opens the real Room database: `desktopModule` brings the builder the core module finishes (ADR 0002). */
class DesktopDatabaseTest {
    // why: DesktopModuleTest's verify() does not look inside definition lambdas, so it passes without the RoomDatabase.Builder the core
    // module's TybaDatabase takes; only resolving the database from the graph fails when desktopModule stops including desktopDatabaseModule
    @Test
    fun theDesktopGraphOpensTheDatabaseFileAndKeepsAPref() = runBlocking {
        val dir = Files.createTempDirectory("tyba-desktop-db").toFile()
        val file = dir.resolve("tyba.db")
        val scope = CoroutineScope(EmptyCoroutineContext)
        val koin = koinApplication {
            allowOverride(true)
            // why: the last module points DatabaseFile at a temp file instead of XDG_DATA_HOME/tyba
            modules(coreModule, desktopModule(scope, { "test" }) { null }, module { single<Path>(DatabaseFile) { file.toOkioPath() } })
        }.koin
        try {
            val prefs = koin.get<PrefStore>()
            prefs.set(BookCustomFontPref, "Atkinson")
            assertEquals("Atkinson", prefs.prefValue(BookCustomFontPref))
            assertTrue(file.exists())
        } finally {
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            scope.cancel()
            // why: getOrNull, so a graph that cannot build the database reports that failure, not a second one from here
            koin.getOrNull<TybaDatabase>()?.close()
            koin.close()
            dir.deleteRecursively()
        }
    }
}
