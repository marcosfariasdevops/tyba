package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import org.koin.core.module.Module
import org.koin.dsl.module

/** Watch together sessions ([WatchTogether]), named after this device. */
public val watchModule: Module = module {
    single { WatchTogether(get<SyncHost>().deviceName, get(Clock), get(IoDispatcher)) }
}
