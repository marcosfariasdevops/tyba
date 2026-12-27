package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.dsl.module

/** The trackers ([Trackers]), signing in to them ([TrackerLogin], [TrackerSignIns]) and sending them the tracked works ([TrackerPush]), ADR 0005. */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's instances to the next
public val trackersModule: Module get() = module {
    single { Trackers(get(), get(Clock)) }
    single { TrackerLogin(get(), get(), get()) }
    single { TrackerSignIns(get(), get(BackgroundScope)) }
    single { TrackerPush(get(), get(), get(), get(Clock), get()) }
}
