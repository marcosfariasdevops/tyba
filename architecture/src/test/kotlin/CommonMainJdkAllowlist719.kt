package io.gitlab.marcosfariasdev.tyba.architecture

// why: files whose commonMain import of java.io, java.nio, java.util.zip is still to migrate (#719); only #719 edits this list, and the rule fails on a stale entry, so it only shrinks
internal val commonMainJdkAllowlist719: Set<String> = setOf(
    "sharedLogic/kotlin/extension/Manual.kt",
    "sharedLogic/kotlin/extension/Runtime.kt",
    "sharedLogic/kotlin/extension/WebViewBackend.kt",
    "sharedLogic/kotlin/extension/WebViewProxy.kt",
    "sharedLogic/kotlin/extension/WebViewSession.kt",
    "sharedLogic/kotlin/library/Backup.kt",
    "sharedLogic/kotlin/library/Imports.kt",
    "sharedLogic/kotlin/library/MihonBackup.kt",
    "sharedLogic/kotlin/library/SourceCache.kt",
    "sharedLogic/kotlin/network/LoopbackProxy.kt",
    "sharedLogic/kotlin/player/Controller.kt",
    "sharedLogic/kotlin/player/Resolve.kt",
    "sharedLogic/kotlin/subtitle/Prepare.kt",
    "sharedLogic/kotlin/sync/SyncSession.kt",
    "sharedLogic/kotlin/sync/Wire.kt",
    "sharedLogic/kotlin/watch/WatchConnection.kt",
    "sharedLogic/kotlin/watch/WatchMessage.kt",
    "sharedUI/kotlin/Firewall.kt",
    "sharedUI/kotlin/ImageGate.kt",
    "sharedUI/kotlin/ImageUrls.kt",
    "sharedUI/kotlin/LibraryScreen.kt",
    "testing/kotlin/FakeWebViewBackend.kt",
    "testing/kotlin/MihonFixture.kt",
)
