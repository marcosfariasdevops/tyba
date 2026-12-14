package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.dsl.module

/** The titles reload after a change of titles language ([TitlesReload], docs/library.md). */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test libraries
// (`testLibrary`) each build a graph that is never closed, so a shared module handed one test's instances to the next
public val titlesModule: Module get() = module {
    single { TitlesReload(get(), get(), get(), get(), get(BackgroundScope), get(Clock), inject(), inject(), inject()) }
}
