package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.dsl.module

/** Signing in to the trackers ([TrackerLogin]) and sending them the tracked works ([TrackerPush]), ADR 0005. */
public val trackersModule: Module = module {
    single { TrackerLogin(get(), get(), get(Clock)) }
    single { TrackerPush(get(), get(), get(), get(Clock), get()) }
}
