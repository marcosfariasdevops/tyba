package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import org.koin.core.module.Module
import org.koin.dsl.koinApplication

/** What the platform's own Koin module binds for the network, device sync and tracker sign-ins: the real services, which a test replaces with the fakes it passes. */
internal expect fun platformServicesModule(): Module

/** The real sockets of device sync on the platform the test runs on. */
public fun platformSyncSockets(): SyncSockets = koinApplication { modules(platformServicesModule()) }.koin.get()
