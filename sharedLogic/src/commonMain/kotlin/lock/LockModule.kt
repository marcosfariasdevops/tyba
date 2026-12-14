package io.gitlab.marcosfariasdev.tyba.sharedlogic.lock

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import org.koin.core.module.Module
import org.koin.dsl.module

/** The app lock's PIN or password and recovery code ([LockSecrets], ADR 0012). */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test libraries
// (`testLibrary`) each build a graph that is never closed, so a shared module handed one test's instances to the next
public val lockModule: Module get() = module {
    single { LockSecrets(get(), get(Clock), get(DefaultDispatcher)) }
}
