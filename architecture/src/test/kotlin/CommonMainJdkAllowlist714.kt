package io.gitlab.marcosfariasdev.tyba.architecture

// why: files whose commonMain import of java.net, javax.net, javax.jmdns, okhttp3 is still to migrate (#714); only #714 edits this list, and the rule fails on a stale entry, so it only shrinks
internal val commonMainJdkAllowlist714: Set<String> = setOf(
    "sharedLogic/kotlin/network/SocketUpstream.kt",
    "sharedLogic/kotlin/sync/Identity.kt",
    "sharedLogic/kotlin/sync/SyncService.kt",
    "sharedLogic/kotlin/sync/SyncSession.kt",
    "sharedLogic/kotlin/sync/TunnelSockets.kt",
    "sharedLogic/kotlin/watch/WatchConnection.kt",
    "sharedLogic/kotlin/watch/WatchGuest.kt",
    "sharedLogic/kotlin/watch/WatchHost.kt",
    "sharedLogic/kotlin/watch/WatchInvite.kt",
)
