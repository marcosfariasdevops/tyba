package io.gitlab.marcosfariasdev.tyba.sharedlogic.item

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** The item menu's actions over [graph]'s repositories and [downloads]. */
// why: named like the class so the tests keep their calls; a call with a graph resolves here
public fun ItemActions(graph: TestGraph, downloads: DownloadManager): ItemActions = ItemActions(graph.history, graph.channels, graph.playlistRepository, graph.queueRepository, downloads, graph.tracking, graph.watchTogether)
