package io.gitlab.marcosfariasdev.tyba.sharedui.notify

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The notification rationale's Koin module (ADR 0002). */
val notificationModule: Module = module {
    viewModelOf(::NotificationRationaleViewModel)
}
