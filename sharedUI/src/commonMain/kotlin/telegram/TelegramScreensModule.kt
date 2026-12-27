package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** Settings › Telegram's Koin module (ADR 0002): the ViewModels of the account's page and of the channel picker, over sharedLogic's `Telegram`. */
val telegramScreensModule: Module = module {
    viewModel { TelegramViewModel(get(), get(), get(Clock)) }
    viewModelOf(::TelegramChannelsViewModel)
}
