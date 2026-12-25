package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.dsl.onClose

/** Watch together sessions ([WatchTogether]), named after this device. */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's instances to the next
public val watchModule: Module get() = module {
    single<WatchProbe> { RepositoryWatchProbe(get(), get(), get(), get()) }
    single { WatchTogether(get<SyncHost>().deviceName, get(Clock), get(), get(IoDispatcher), get()) } onClose { it?.close() }
}
