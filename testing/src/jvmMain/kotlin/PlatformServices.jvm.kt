package io.gitlab.marcosfariasdev.tyba.testing

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.JsseSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.SocketLoopbackRedirects
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformServicesModule(): Module = module {
    single<NetworkEngine.Factory> { OkHttpNetworkEngine }
    single<LoopbackProxies> { SocketLoopbackProxies(get()) }
    single<SyncSockets> { JsseSyncSockets() }
    single<LoopbackRedirects> { SocketLoopbackRedirects(get(IoDispatcher)) }
}
