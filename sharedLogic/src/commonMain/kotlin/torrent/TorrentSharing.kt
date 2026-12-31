package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

/** How much of what was downloaded of a torrent was [sent] on, in times its size, and the [goal] where that ends. */
public data class TorrentSharing(val sent: Double, val goal: Double)
