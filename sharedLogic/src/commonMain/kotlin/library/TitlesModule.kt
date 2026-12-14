package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.dsl.module

/** The titles reload after a change of titles language ([TitlesReload], docs/library.md). */
public val titlesModule: Module = module {
    single { TitlesReload(get(), get(), get(), get(), get(BackgroundScope), get(Clock), inject(), inject(), inject()) }
}
