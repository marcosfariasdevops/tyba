package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DarwinNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.IosLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IosSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.IosLoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformServicesModule(): Module = module {
    single<NetworkEngine.Factory> { DarwinNetworkEngine }
    single<LoopbackProxies> { IosLoopbackProxies() }
    single<SyncSockets> { IosSyncSockets() }
    // why: a test shows no window, so the page opens nowhere and nothing closes it
    single<LoopbackRedirects> { IosLoopbackRedirects { _, _ -> {} } }
}
