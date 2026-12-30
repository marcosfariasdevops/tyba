package io.gitlab.marcosfariasdev.tyba.sharedlogic.di

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MediaHttpClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerParts
import org.koin.core.module.Module
import org.koin.dsl.module

/** The player controller over the platform's `PlayerEngine`, on [AppScope]. */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's instances to the next
public val playerModule: Module get() = module {
    single {
        PlayerParts(
            prefs = get(),
            device = get(),
            history = get(),
            streams = get(),
            queue = get(),
            series = get(),
            sourceRelay = get(),
            tunnelControl = get(),
            watchTogether = get(),
            http = get(MediaHttpClient),
            ioDispatcher = get(IoDispatcher),
            cacheDir = get(CacheDir),
            clock = get(Clock),
        )
    }
    single { PlayerController(get(), get(), get(AppScope)) }
}
