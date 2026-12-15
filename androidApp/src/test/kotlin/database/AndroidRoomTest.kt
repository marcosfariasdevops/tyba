package io.gitlab.marcosfariasdev.tyba.database

import android.app.Application
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.androidCoreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookCustomFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.coreModule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.koinApplication
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// why: #767, sharedLogic's host test runs commonTest against the JVM Room and SQLite variants, so the Android Room runtime, the
// Android-generated database and the Android bundled driver only run here, in the app's unit tests on Robolectric's Android framework.
// The plain Application keeps TybaApp.onCreate (crash store, diagnostics) out of a test about the database.
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AndroidRoomTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Test fun theUnitTestsRunTheAndroidSqliteApi() {
        // why: the JVM variant of androidx.sqlite lacks the SupportSQLite API, so loading it throws ClassNotFoundException if the JVM
        // artifacts replace the Android ones
        Class.forName("androidx.sqlite.db.SupportSQLiteDatabase")
    }

    @Test fun theCoreGraphCreatesTheDatabaseFileAndKeepsAPref() = runBlocking {
        val koin = koinApplication {
            androidContext(app)
            modules(coreModule, androidCoreModule)
        }.koin
        val prefs = koin.get<PrefStore>()
        try {
            prefs.set(BookCustomFontPref, "Atkinson")
            assertEquals("Atkinson", prefs.prefValue(BookCustomFontPref))
            assertTrue(app.getDatabasePath("tyba.db").exists())
        } finally {
            // why: the app holds the database for the process, so the test stops only the graph's jobs; Robolectric gives each test a new
            // Application and data dir, and the open tyba.db connection goes with the test JVM
            koin.get<CoroutineScope>(BackgroundScope).cancel()
            koin.close()
        }
    }

    @Test fun androidGeneratedDaoKeepsARowAcrossReopen() = runBlocking {
        val path = app.getDatabasePath("reopen.db").absolutePath
        val first = Room.databaseBuilder<TybaDatabase>(app, path).setDriver(BundledSQLiteDriver()).build()
        try {
            first.settings().put(Setting("host-test", "written"))
        } finally {
            first.close()
        }
        val reopened = Room.databaseBuilder<TybaDatabase>(app, path).setDriver(BundledSQLiteDriver()).build()
        try {
            assertEquals("written", reopened.settings().get("host-test"))
        } finally {
            reopened.close()
        }
    }
}
