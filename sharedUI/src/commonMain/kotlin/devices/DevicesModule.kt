package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Settings › Devices' Koin module (ADR 0002): the ViewModel of the Devices page, a device's page and the sync review notices. */
val devicesModule: Module = module {
    // why: the sync service and its host live on Library until its split goes on; factories, so a graph started again over another Library (each test's) never keeps the last one's
    factory { get<Library>().deviceSync }
    factory { get<Library>().syncHost }
    viewModelOf(::DevicesViewModel)
}
