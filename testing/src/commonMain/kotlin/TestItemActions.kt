package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager

/** The item menu's actions over [library]'s repositories and [downloads]. */
// why: named like the class so the tests keep their calls from before Koin built its parts (#951); a call with a library resolves here
public fun ItemActions(library: Library, downloads: DownloadManager): ItemActions = ItemActions(library.history, library.channels, library.playlistRepository, library.queueRepository, downloads)
