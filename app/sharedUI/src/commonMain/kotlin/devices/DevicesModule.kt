package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Settings › Devices, sync & backup's Koin module (ADR 0002): the ViewModels of the Devices page (a device's page and the sync review notices with it) and of pairing and the connection check, over sharedLogic's `SyncService`. */
val devicesModule: Module = module {
    viewModelOf(::DevicesViewModel)
    viewModelOf(::PairingViewModel)
}
