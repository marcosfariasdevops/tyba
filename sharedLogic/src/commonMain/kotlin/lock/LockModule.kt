package io.gitlab.marcosfariasdev.tyba.sharedlogic.lock

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import org.koin.core.module.Module
import org.koin.dsl.module

/** The app lock's PIN or password and recovery code ([LockSecrets], ADR 0012). */
public val lockModule: Module = module {
    single { LockSecrets(get(), get(Clock), get(DefaultDispatcher)) }
}
