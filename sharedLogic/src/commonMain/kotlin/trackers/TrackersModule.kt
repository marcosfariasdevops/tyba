package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.dsl.module

/** Signing in to the trackers ([TrackerLogin], ADR 0005); the platform's `Library` holds each instance while the split from it goes on, so both hand out the same one. */
public val trackersModule: Module = module {
    single { get<Library>().trackerLogin }
}
