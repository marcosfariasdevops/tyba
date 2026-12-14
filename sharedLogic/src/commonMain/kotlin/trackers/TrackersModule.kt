package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.dsl.module

/** Signing in to the trackers ([TrackerLogin]) and sending them the tracked works ([TrackerPush]), ADR 0005. */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test libraries
// (`testLibrary`) each build a graph that is never closed, so a shared module handed one test's instances to the next
public val trackersModule: Module get() = module {
    single { TrackerLogin(get(), get(), get(Clock)) }
    single { TrackerPush(get(), get(), get(), get(Clock), get()) }
}
