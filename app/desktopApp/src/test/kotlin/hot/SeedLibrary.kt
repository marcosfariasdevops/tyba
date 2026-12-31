package io.gitlab.marcosfariasdev.tyba.desktop.hot

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopCacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.desktopDataDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.Showcase
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.Thumbs
import io.gitlab.marcosfariasdev.tyba.testing.plus
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import java.io.File

/**
 * Seeds the library the journey uses into the data dir the desktop app opens next, for `scripts/dev/hot.sh` (the :app:desktopApp:hotSeed
 * task). [args] holds the path of harness/fixtures. It writes only a new library under XDG_DATA_HOME and its images under XDG_CACHE_HOME,
 * never a library that exists.
 */
fun main(args: Array<String>) {
    val data = desktopDataDir()
    requireUnder("XDG_DATA_HOME", data)
    requireUnder("XDG_CACHE_HOME", desktopCacheDir())
    val library = File(data, "tyba.db")
    check(!library.exists()) { "$library exists: hotSeed writes only a new library" }
    // why: the app shows a local image only from its cache dir or a download folder (ADR 0004)
    val images = File(desktopCacheDir(), "fixture")
    data.mkdirs()
    TestThreads().use { threads ->
        val db = Room.databaseBuilder<TybaDatabase>(library.path).setDriver(BundledSQLiteDriver()).build()
        val fixture = AppFixture(
            db,
            FakeEngine(),
            FakeDownloadHost(data.toOkioPath() / "downloads"),
            threads.scope(),
            newGraph = { d, clock -> TestGraph(d, scope = threads.scope(), clock = clock, cacheDir = desktopCacheDir().toOkioPath()) },
        )
        runBlocking {
            try {
                fixture.seed(Showcase(Thumbs(File(images, "thumbs"))).all(File(args.single()), File(images, "comic")) + Showcase.stableLook)
            } finally {
                fixture.close()
            }
        }
    }
    println("seeded $library")
}

// why: Windows and macOS ignore the XDG variables, so the app's dirs there are the user's own
private fun requireUnder(variable: String, dir: File) {
    val root = checkNotNull(System.getenv(variable)?.takeIf { it.isNotEmpty() }) { "$variable is not set: run through scripts/dev/hot.sh" }
    check(dir.startsWith(File(root))) { "$dir is not under $variable ($root)" }
}
