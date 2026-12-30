package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguage
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import okio.Path

/** The player's parts over [graph], as `playerModule` builds them over the app's graph. */
public fun playerParts(graph: TestGraph): PlayerParts = PlayerParts(
    graph.prefs,
    graph.device,
    graph.history,
    graph.streams,
    graph.queueRepository,
    graph.seriesRepository,
    graph.sourceRelay,
    graph.tunnelControl,
    graph.watchTogether,
    graph.get(),
    graph.http,
    graph.ioDispatcher,
    graph.cacheDir,
    graph.clock,
)

/** A player over [graph]. */
// why: named like the class so the tests keep their calls; the class takes PlayerParts, so a call with a graph resolves here
public fun PlayerController(
    graph: TestGraph,
    engine: PlayerEngine,
    scope: CoroutineScope,
    systemLanguage: () -> String = ::deviceLanguage,
    subtitleDir: Path? = null,
): PlayerController = playerParts(graph).let { parts ->
    if (subtitleDir == null) PlayerController(parts, engine, scope, systemLanguage) else PlayerController(parts, engine, scope, systemLanguage, subtitleDir)
}
