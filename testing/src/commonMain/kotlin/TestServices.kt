package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.appHttpClient
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope

/** A download queue over [library]'s graph, as the tests built one before Koin named its parts (#951). */
// why: named like the class so the tests keep their calls; the class takes its parts one by one, so a call with a library resolves here
public fun DownloadManager(
    library: Library,
    host: DownloadHost,
    http: HttpClient = appHttpClient(),
    scope: CoroutineScope = library.scope,
    systemLanguage: () -> String = ::deviceLanguage,
): DownloadManager = DownloadManager(
    db = library.testGraph().get(),
    prefs = library.prefs,
    device = library.device,
    gatekeeper = library.gatekeeper,
    sourceCalls = library.sourceCalls,
    sourceRelay = library.sourceRelay,
    streamRepository = library.streams,
    seriesRepository = library.seriesRepository,
    thisDevice = library.thisDevice,
    workReader = library.workReader,
    clock = library.clock,
    host = host,
    scope = scope,
    http = http,
    systemLanguage = systemLanguage,
)
