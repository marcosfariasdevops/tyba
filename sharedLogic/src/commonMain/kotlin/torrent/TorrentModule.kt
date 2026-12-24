package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.Path
import org.koin.core.module.Module
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module

/** Where the data of torrents stands while it plays or arrives; [CacheDir] unless the platform module binds it. What nobody here uses is deleted from its `torrents` and `torrent-subtitles`. */
public val TorrentDir: Qualifier = named("torrentDir")

/** The torrents of the app ([Torrents], ADR 0028) over the platform's [TorrentEngine] and [LoopbackSocks][io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackSocks], when its module binds them. */
// why: a getter, so each graph gets its own module (see repositoryModule)
public val torrentModule: Module get() = module {
    single {
        val downloads = get<TybaDatabase>().downloads()
        Torrents(get(), get(), get(), get(BackgroundScope), torrentDir() / "torrents", systemFileSystem(), getOrNull(), getOrNull()) { downloads.unfinished(TORRENT_SOURCE).toSet() }
    }
    single { TorrentPlayback(get(), get(), get(), getOrNull(), get(BackgroundScope), torrentDir() / "torrent-subtitles", systemFileSystem(), TorrentWaits(), get(IoDispatcher)) }
    single { TorrentDownloads(get(), get(), get(), get(BackgroundScope), systemFileSystem(), TorrentWaits(), get(IoDispatcher)) }
    single { TorrentCovers(get(), get()) }
    single { AddedTorrents(get(), get(), get(Clock), get(BackgroundScope), get(DefaultDispatcher)) }
}

private fun Scope.torrentDir(): Path = getOrNull(TorrentDir) ?: get(CacheDir)
