package io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import org.koin.core.module.Module
import org.koin.dsl.module

/** DeArrow's lookups ([BrandingCache]). */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test libraries
// (`testLibrary`) each build a graph that is never closed, so a shared module handed one test's instances to the next
public val integrationsModule: Module get() = module {
    single { BrandingCache(get(), get(BackgroundScope)) }
}
