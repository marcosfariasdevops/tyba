package io.gitlab.marcosfariasdev.tyba.architecture

// why: files whose commonMain import of java.security, javax.crypto is still to migrate (#721); only #721 edits this list, and the rule fails on a stale entry, so it only shrinks
internal val commonMainJdkAllowlist721: Set<String> = setOf(
    "sharedLogic/kotlin/book/CustomFonts.kt",
    "sharedLogic/kotlin/book/LocalBooks.kt",
    "sharedLogic/kotlin/download/Artifact.kt",
    "sharedLogic/kotlin/extension/Signing.kt",
    "sharedLogic/kotlin/library/BackupCrypto.kt",
    "sharedLogic/kotlin/library/ExternalIds.kt",
    "sharedLogic/kotlin/library/SyncIds.kt",
    "sharedLogic/kotlin/lock/LockSecret.kt",
    "sharedLogic/kotlin/network/LoopbackProxy.kt",
    "sharedLogic/kotlin/network/MullvadApi.kt",
    "sharedLogic/kotlin/network/WireGuardKeys.kt",
    "sharedLogic/kotlin/network/WireproxyTunnel.kt",
    "sharedLogic/kotlin/player/Resolve.kt",
    "sharedLogic/kotlin/subtitle/Prepare.kt",
    "sharedLogic/kotlin/sync/Identity.kt",
    "sharedLogic/kotlin/sync/Pairing.kt",
    "sharedLogic/kotlin/sync/PairingSession.kt",
    "sharedLogic/kotlin/sync/SyncService.kt",
    "sharedLogic/kotlin/trackers/OAuth.kt",
    "sharedLogic/kotlin/watch/WatchConnection.kt",
)
