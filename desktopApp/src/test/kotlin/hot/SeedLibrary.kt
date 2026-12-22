package io.gitlab.marcosfariasdev.tyba.desktop.hot

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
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
 * Seeds the library the journey uses into the data dir the desktop app opens next, for `scripts/dev/hot.sh` (the :desktopApp:hotSeed
 * task). [args] holds the path of harness/fixtures. It writes only a new library under XDG_DATA_HOME, never one that exists.
 */
fun main(args: Array<String>) {
    val root = File(checkNotNull(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotEmpty() }) { "XDG_DATA_HOME is not set: run through scripts/dev/hot.sh" })
    val data = desktopDataDir()
    // why: Windows and macOS ignore XDG_DATA_HOME, so the data dir there is the user's own
    check(data.startsWith(root)) { "$data is not under XDG_DATA_HOME ($root)" }
    val library = File(data, "tyba.db")
    check(!library.exists()) { "$library exists: hotSeed writes only a new library" }
    // why: beside the app's data dir, so its own clean-up never removes the images the rows point to
    val images = File(root, "fixture")
    data.mkdirs()
    TestThreads().use { threads ->
        val db = Room.databaseBuilder<TybaDatabase>(library.path).setDriver(BundledSQLiteDriver()).build()
        val fixture = AppFixture(
            db,
            FakeEngine(),
            FakeDownloadHost(File(root, "downloads")),
            threads.scope(),
            newGraph = { d, clock -> TestGraph(d, scope = threads.scope(), clock = clock, cacheDir = File(root, "seed-cache").toOkioPath()) },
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
