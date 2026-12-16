package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin

/**
 * The app's graph below the UI, built once for a test or a shot: [graph] over [db], a [controller] on a [FakeEngine]
 * and [downloads] on a [FakeDownloadHost], the last two made when first used. The UI host wraps them in its `PlayerUi`.
 * [seed] writes named [Scenario]s.
 */
public class AppFixture(
    public val db: TybaDatabase = testDatabase(),
    public val engine: PlayerEngine = FakeEngine(),
    downloadHost: DownloadHost = FakeDownloadHost(manifestsOn = true),
    playerScope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
    newGraph: (db: TybaDatabase, clock: () -> Long) -> TestGraph = { d, clock -> testGraph(db = d, clock = clock) },
) {
    private var pinned: Long? = null
    public val graph: TestGraph = newGraph(db) { pinned ?: System.currentTimeMillis() }
    private val madeController = lazy { PlayerController(graph, engine, playerScope) }
    public val controller: PlayerController by madeController

    /** Not started: queued downloads stay as seeded rows and nothing touches the network. */
    public val downloads: DownloadManager by lazy { DownloadManager(graph, downloadHost) }

    public suspend fun seed(vararg scenarios: Scenario) {
        scenarios.forEach { it.seed(this) }
    }

    /** Runs [block] with the graph's clock stopped at [millis], for rows that record when they happened. */
    public suspend fun <T> at(millis: Long, block: suspend TestGraph.() -> T): T {
        pinned = millis
        try {
            return graph.block()
        } finally {
            pinned = null
        }
    }

    /** Stops the player and the graph's background work, then closes [db]. */
    public suspend fun close() {
        if (madeController.isInitialized()) controller.close()
        // why: closing the DB under a running repository flow crashes SQLite natively (SIGSEGV) and fails later work with "Connection pool is closed"
        graph.scope.coroutineContext[Job]?.cancelAndJoin()
        db.close()
    }
}

/** A named state of the library to start from. Writes through the graph's repositories wherever they have an API for the rows. */
public fun interface Scenario {
    public suspend fun seed(f: AppFixture)
}

public operator fun Scenario.plus(next: Scenario): Scenario = Scenario {
    seed(it)
    next.seed(it)
}
