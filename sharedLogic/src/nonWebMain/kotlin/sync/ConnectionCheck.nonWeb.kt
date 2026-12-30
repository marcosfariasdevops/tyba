package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import kotlinx.coroutines.CoroutineScope

/** A connection check over this service, its probes running in [scope] (the screen's). */
public fun SyncService.connectionCheck(scope: CoroutineScope): ConnectionCheck = ConnectionCheck(scope, { knownAddresses(it) }, { probe(it) })
