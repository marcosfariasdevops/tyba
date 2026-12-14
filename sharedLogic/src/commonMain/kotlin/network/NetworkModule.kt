package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.dsl.module

/** The WireGuard tunnel's control ([TunnelControl], ADR 0009); the platform's `Library` holds each instance while the split from it goes on, so both hand out the same one. */
public val networkModule: Module = module {
    single { get<Library>().tunnelControl }
}
