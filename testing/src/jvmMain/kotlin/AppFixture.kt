package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManifestFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import java.io.File
import java.nio.file.Files

/**
 * The app's graph below the UI, built once for a test or a shot: [library] over [db], a [controller] on a [FakeEngine]
 * and [downloads] on a [FakeDownloadHost], the last two made when first used. The UI host wraps them in its `PlayerUi`.
 * [seed] writes named [Scenario]s.
 */
public class AppFixture(
    public val db: TybaDatabase = testDatabase(),
    public val engine: PlayerEngine = FakeEngine(),
    downloadHost: DownloadHost = FakeDownloadHost(),
    playerScope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
    newLibrary: (db: TybaDatabase, clock: () -> Long) -> Library = { d, clock -> testLibrary(db = d, clock = clock) },
) {
    private var pinned: Long? = null
    public val library: Library = newLibrary(db) { pinned ?: System.currentTimeMillis() }
    private val madeController = lazy { PlayerController(library, engine, playerScope) }
    public val controller: PlayerController by madeController

    /** Not started: queued downloads stay as seeded rows and nothing touches the network. */
    public val downloads: DownloadManager by lazy { DownloadManager(library, downloadHost) }

    public suspend fun seed(vararg scenarios: Scenario) {
        scenarios.forEach { it.seed(this) }
    }

    /** Runs [block] with the library's clock stopped at [millis], for rows that record when they happened. */
    public suspend fun <T> at(millis: Long, block: suspend Library.() -> T): T {
        pinned = millis
        try {
            return library.block()
        } finally {
            pinned = null
        }
    }

    /** Stops the player and the library's work, then closes [db]. */
    public suspend fun close() {
        if (madeController.isInitialized()) controller.close()
        // why: closing the DB under a running library flow crashes SQLite natively (SIGSEGV) and fails later work with "Connection pool is closed"
        library.scope.coroutineContext[Job]?.cancelAndJoin()
        db.close()
    }
}

/** A named state of the library to start from. Writes through [Library] wherever it has an API for the rows. */
public fun interface Scenario {
    public suspend fun seed(f: AppFixture)
}

public operator fun Scenario.plus(next: Scenario): Scenario = Scenario {
    seed(it)
    next.seed(it)
}

/** A download host with fixed [locations] that never muxes or fetches. */
public class FakeDownloadHost(
    private val locations: List<DownloadLocation> = listOf(DownloadLocation(Files.createTempDirectory("tyba-test-dl").toString())),
) : DownloadHost {
    override fun locations(): List<DownloadLocation> = locations
    override fun unmetered(): Boolean = true
    override val muxExtension: String = "mkv"
    override val manifests: ManifestFetcher = ManifestFetcher { _, _, _, _, _, _ -> }
    override suspend fun mux(video: File, audio: File, out: File) {}
}
