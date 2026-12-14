package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import org.koin.core.module.Module
import org.koin.dsl.module

/** DeArrow's lookups ([BrandingCache]); the platform's `Library` holds each instance while the split from it goes on, so both hand out the same one. */
public val integrationsModule: Module = module {
    single { get<Library>().branding }
}
