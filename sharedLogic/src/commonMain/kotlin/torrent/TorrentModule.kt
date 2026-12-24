package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import org.koin.core.module.Module
import org.koin.dsl.module

/** The torrents of the app ([Torrents], ADR 0028) over the platform's [TorrentEngine] and [LoopbackSocks][io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackSocks], when its module binds them. */
// why: a getter, so each graph gets its own module (see repositoryModule)
public val torrentModule: Module get() = module {
    single { Torrents(get(), get(), get(), get(BackgroundScope), get<okio.Path>(CacheDir) / "torrents", systemFileSystem(), getOrNull(), getOrNull()) }
    single { TorrentPlayback(get(), get(), get(), getOrNull(), get(BackgroundScope), get<okio.Path>(CacheDir) / "torrent-subtitles", systemFileSystem(), TorrentWaits(), get(IoDispatcher)) { getOrNull<DownloadHost>()?.freeBytes(get(CacheDir)) } }
    single { AddedTorrents(get(), get(), get(Clock), get(BackgroundScope), get(DefaultDispatcher)) }
}
