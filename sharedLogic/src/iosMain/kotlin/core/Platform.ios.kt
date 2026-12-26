package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import androidx.room.Room
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.BonjourDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import okio.Path
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.UIKit.UIDevice

/** iOS's Room entry point (ADR 0002): the builder for the database at [DatabaseFile]. */
// why: a getter, so each graph gets its own module (see repositoryModule)
public val iosDatabaseModule: Module get() = module {
    single { Room.databaseBuilder<TybaDatabase>(get<Path>(DatabaseFile).toString()) }
}

/** iOS's facts for device sync: the device's name and system, Bonjour, and [appVersion]. */
public fun iosSyncHost(appVersion: suspend () -> String? = { null }): SyncHost {
    val device = UIDevice.currentDevice
    return SyncHost(BonjourDiscovery(), device.name, "${device.systemName} ${device.systemVersion} · ${device.model}", appVersion)
}
