package io.gitlab.marcosfariasdev.tyba.architecture

// why: files whose commonMain import of java.security, javax.crypto is still to migrate (#721); only #721 edits this list, and the rule fails on a stale entry, so it only shrinks
internal val commonMainJdkAllowlist721: Set<String> = setOf(
    "sharedLogic/kotlin/sync/Identity.kt",
    "sharedLogic/kotlin/sync/Pairing.kt",
    "sharedLogic/kotlin/sync/PairingSession.kt",
    "sharedLogic/kotlin/sync/SyncService.kt",
    "sharedLogic/kotlin/watch/WatchConnection.kt",
)
