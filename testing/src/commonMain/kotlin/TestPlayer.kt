package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import kotlinx.coroutines.CoroutineScope
import okio.Path

/** The player's parts over [library], as `playerModule` builds them over the app's graph. */
public fun playerParts(library: Library): PlayerParts = PlayerParts(
    library.prefs,
    library.device,
    library.history,
    library.streams,
    library.queueRepository,
    library.seriesRepository,
    library.sourceRelay,
    library.tunnelControl,
    library.watchTogether,
    library.http,
    library.ioDispatcher,
    library.cacheDir,
    library.clock,
)

/** A player over [library]'s graph, as the tests built one before Koin named its parts (#951). */
// why: named like the class so the tests keep their calls; the class takes PlayerParts, so a call with a library resolves here
public fun PlayerController(
    library: Library,
    engine: PlayerEngine,
    scope: CoroutineScope,
    systemLanguage: () -> String = { java.util.Locale.getDefault().language },
    subtitleDir: Path? = null,
): PlayerController = playerParts(library).let { parts ->
    if (subtitleDir == null) PlayerController(parts, engine, scope, systemLanguage) else PlayerController(parts, engine, scope, systemLanguage, subtitleDir)
}
