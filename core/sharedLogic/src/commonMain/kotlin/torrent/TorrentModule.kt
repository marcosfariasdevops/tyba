package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import org.koin.core.qualifier.Qualifier
import org.koin.core.qualifier.named

/** Where the data of torrents stands while it plays or arrives; [CacheDir] unless the platform module binds it. What nobody here uses is deleted from its `torrents` and `torrent-subtitles`. */
public val TorrentDir: Qualifier = named("torrentDir")
