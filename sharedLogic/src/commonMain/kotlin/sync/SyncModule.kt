package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.dsl.module

/** Device sync ([SyncService]) and the source relay over paired devices ([SourceRelay], ADR 0007); the platform's `Library` holds each instance while the split from it goes on, so both hand out the same one. */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test libraries
// (`testLibrary`) each build a graph that is never closed, so a shared module handed one test's instances to the next
public val syncModule: Module get() = module {
    single { get<Library>().deviceSync }
    single { get<Library>().sourceRelay }
}
