package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import org.koin.core.module.Module
import org.koin.dsl.module

/** DeArrow's lookups ([BrandingCache]). */
public val integrationsModule: Module = module {
    single { BrandingCache(get(), get(BackgroundScope)) }
}
