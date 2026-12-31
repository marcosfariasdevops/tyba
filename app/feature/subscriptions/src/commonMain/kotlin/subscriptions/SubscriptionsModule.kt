package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JointMediaRoute
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module

/** The subscriptions feature's Koin module (ADR 0002): the ViewModels of Subscriptions, Groups, Channel, the media of several channels and Failed subscriptions, with the SavedStateHandle Koin hands each destination. */
val subscriptionsModule: Module = module {
    viewModel { SubscriptionsViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(DefaultDispatcher)) }
    viewModelOf(::GroupsViewModel)
    // why: the channel's page takes the route it opens for, a Koin parameter from its destination, beside the SavedStateHandle of its back stack entry
    viewModel { params -> ChannelViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), params.get(), get()) }
    viewModel { params -> JointMediaViewModel(get(), get(), get(), get(), params.get()) }
    viewModelOf(::FailedSubscriptionsViewModel)
    viewModelOf(::MediaViewerViewModel)
}

/** The Koin parameters of the [JointMediaViewModel] of [route]. */
fun jointMediaParameters(route: JointMediaRoute): ParametersDefinition = { parametersOf(route) }

/** The Koin parameters of the [ChannelViewModel] of [route]. */
// why: built here, so the destination hands them to koinViewModel without reaching Koin's parameter API itself (ArchitectureTest)
fun channelParameters(route: ChannelRoute): ParametersDefinition = { parametersOf(route) }
