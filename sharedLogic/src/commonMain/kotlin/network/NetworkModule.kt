package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * The app's network ([AppNetwork]), the WireGuard tunnel's control ([TunnelControl], ADR 0009) over the platform's [Tunnel], when its module binds one, and the stored proxy
 * and resolver ([NetworkPreferences]); [startAppNetwork] puts the app's requests on them.
 */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's instances to the next
public val networkModule: Module get() = module {
    single { AppNetwork(get()) }
    single { TunnelControl(get(), get(), get(BackgroundScope), get(Clock), getOrNull<Tunnel>(), get()) }
    single { NetworkPreferences(get(), get(), get(BackgroundScope), get(), get()) }
}
