package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.locale.deviceLanguage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDownloads
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope

/** A download queue over [library]'s parts whose item lookups ([resolve], [pages]) a test replaces; the defaults are the app's. */
internal fun downloadManager(
    library: TestGraph,
    host: DownloadHost,
    http: HttpClient,
    scope: CoroutineScope = library.scope,
    systemLanguage: () -> String = ::deviceLanguage,
    resolve: suspend (PlayItem) -> Pair<Detail?, Streams> = { library.streams.resolveMedia(it, forDownload = true).let { r -> r.detail to r.streams } },
    pages: suspend (PlayItem) -> Pages = { library.seriesRepository.chapterPages(it.source, it.itemId, forDownload = true) },
    seriesRepository: SeriesRepository = library.seriesRepository,
    torrents: TorrentDownloads = library.get(),
): DownloadManager = DownloadManager(
    db = library.db,
    prefs = library.prefs,
    device = library.device,
    gatekeeper = library.gatekeeper,
    sourceCalls = library.sourceCalls,
    sourceRelay = library.sourceRelay,
    streamRepository = library.streams,
    seriesRepository = seriesRepository,
    thisDevice = library.thisDevice,
    workReader = library.workReader,
    torrents = torrents,
    clock = library.clock,
    host = host,
    scope = scope,
    http = http,
    systemLanguage = systemLanguage,
    resolve = resolve,
    pages = pages,
    network = library.network,
)
