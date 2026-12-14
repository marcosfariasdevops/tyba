package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.dsl.module

/** Device sync ([SyncService]) and the source relay over paired devices ([SourceRelay], ADR 0007); the platform's `Library` holds each instance while the split from it goes on, so both hand out the same one. */
public val syncModule: Module = module {
    single { get<Library>().deviceSync }
    single { get<Library>().sourceRelay }
}
