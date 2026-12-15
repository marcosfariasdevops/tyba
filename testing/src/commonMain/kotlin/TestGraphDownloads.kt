package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.appHttpClient
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope

/** A download queue over [graph]'s parts. */
// why: named like the class so the tests keep their calls; the class takes its parts one by one, so a call with a graph resolves here
public fun DownloadManager(
    graph: TestGraph,
    host: DownloadHost,
    http: HttpClient = appHttpClient(),
    scope: CoroutineScope = graph.scope,
    systemLanguage: () -> String = ::deviceLanguage,
): DownloadManager = DownloadManager(
    db = graph.db,
    prefs = graph.prefs,
    device = graph.device,
    gatekeeper = graph.gatekeeper,
    sourceCalls = graph.sourceCalls,
    sourceRelay = graph.sourceRelay,
    streamRepository = graph.streams,
    seriesRepository = graph.seriesRepository,
    thisDevice = graph.thisDevice,
    workReader = graph.workReader,
    clock = graph.clock,
    host = host,
    scope = scope,
    http = http,
    systemLanguage = systemLanguage,
)
