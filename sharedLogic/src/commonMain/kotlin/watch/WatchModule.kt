package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.dsl.module

/** Watch together sessions ([WatchTogether]); the platform's `Library` holds each instance while the split from it goes on, so both hand out the same one. */
public val watchModule: Module = module {
    single { get<Library>().watchTogether }
}
