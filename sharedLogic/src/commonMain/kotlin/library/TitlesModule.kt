package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import org.koin.core.module.Module
import org.koin.dsl.module

/** The titles reload after a change of titles language ([TitlesReload], docs/library.md); the platform's [Library] holds the instance while the split from it goes on, so both hand out the same one. */
public val titlesModule: Module = module {
    single { get<Library>().titles }
}
