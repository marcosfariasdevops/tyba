package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The WireGuard tunnel's control ([TunnelControl], ADR 0009) over the platform's [Tunnel], when its module binds one, and the stored proxy
 * and resolver ([NetworkPreferences]); [startAppNetwork] puts the app's requests on them.
 */
public val networkModule: Module = module {
    single { TunnelControl(get(), get(), get(BackgroundScope), get(Clock), getOrNull<Tunnel>()) }
    single { NetworkPreferences(get(), get(), get(BackgroundScope), get()) }
}
