package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The subscriptions feature's Koin module (ADR 0002): the ViewModels of Subscriptions, Groups, Channel and Failed subscriptions, with the SavedStateHandle Koin hands each destination. */
val subscriptionsModule: Module = module {
    viewModelOf(::SubscriptionsViewModel)
    viewModelOf(::GroupsViewModel)
    viewModelOf(::ChannelViewModel)
    viewModelOf(::FailedSubscriptionsViewModel)
}
