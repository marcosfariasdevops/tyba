package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.dsl.onClose

/**
 * Device sync ([SyncService]), this device's identity ([ThisDevice]) and the source relay over paired devices ([SourceRelay], ADR 0007).
 * A graph that binds its own [RelayPeers] (a test's fake peers) relays through those instead of device sync.
 */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's instances to the next
public val syncModule: Module get() = module {
    single {
        // why: lazy, so building device sync does not build the media links' copies and the tracking under them; a peer's changes come later
        val copies = inject<Copies>()
        SyncService(get(), get(), get(), get(Clock), get(), get(), get(), ioDispatcher = get(IoDispatcher), onApplied = { copies.value.rematchAfterSync(it) })
    } onClose { it?.close() }
    single { ThisDevice(get()) }
    single {
        // why: lazy, so the relay asks device sync for its peers only once a source goes through one
        val sync = inject<SyncService>()
        SourceRelay(get(), getOrNull<RelayPeers>() ?: SyncRelayPeers { sync.value })
    }
}
