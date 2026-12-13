package io.gitlab.marcosfariasdev.tyba.architecture

// why: files whose commonMain import of java.net, javax.net, javax.jmdns, okhttp3 is still to migrate (#714); only #714 edits this list, and the rule fails on a stale entry, so it only shrinks
internal val commonMainJdkAllowlist714: Set<String> = setOf(
    "sharedLogic/kotlin/extension/PublicOnlyDns.kt",
    "sharedLogic/kotlin/extension/ServerSetting.kt",
    "sharedLogic/kotlin/extension/WebViewProxy.kt",
    "sharedLogic/kotlin/network/BlockSwitch.kt",
    "sharedLogic/kotlin/network/LoopbackProxy.kt",
    "sharedLogic/kotlin/network/Network.kt",
    "sharedLogic/kotlin/network/WireGuardConfig.kt",
    "sharedLogic/kotlin/network/WireproxyTunnel.kt",
    "sharedLogic/kotlin/subtitle/Prepare.kt",
    "sharedLogic/kotlin/sync/Addresses.kt",
    "sharedLogic/kotlin/sync/Discovery.kt",
    "sharedLogic/kotlin/sync/Identity.kt",
    "sharedLogic/kotlin/sync/RelayProxy.kt",
    "sharedLogic/kotlin/sync/SyncService.kt",
    "sharedLogic/kotlin/sync/SyncSession.kt",
    "sharedLogic/kotlin/sync/Tunnel.kt",
    "sharedLogic/kotlin/trackers/LoopbackRedirect.kt",
    "sharedLogic/kotlin/watch/WatchConnection.kt",
    "sharedLogic/kotlin/watch/WatchGuest.kt",
    "sharedLogic/kotlin/watch/WatchHost.kt",
    "sharedLogic/kotlin/watch/WatchInvite.kt",
    "sharedUI/kotlin/ImageUrls.kt",
)
