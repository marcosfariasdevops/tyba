package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInSources
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

/** The Telegram account of this device ([Telegram], ADR 0029) over the platform's [TelegramHost], when its module binds one. */
// why: a getter, so each graph gets its own module (see repositoryModule)
public val telegramModule: Module get() = module {
    single { Telegram(get(), get(), get(BackgroundScope), get(IoDispatcher), getOrNull(), getOrNull()) }
    single { TelegramSources(get(), getOrNull(), get(BackgroundScope), get(IoDispatcher), get(Clock)) } bind BuiltInSources::class
}
