package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Settings › Devices' Koin module (ADR 0002): the ViewModels of the Devices page (a device's page and the sync review notices with it) and of pairing and the connection check. */
val devicesModule: Module = module {
    // why: the sync service lives on Library until its split goes on; a factory, so a graph started again over another Library (each test's) never keeps the last one's. Its SyncHost is coreModule's
    factory { get<Library>().deviceSync }
    viewModelOf(::DevicesViewModel)
    viewModelOf(::PairingViewModel)
}
