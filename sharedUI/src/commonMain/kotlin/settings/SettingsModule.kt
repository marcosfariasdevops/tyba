package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviders
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Settings' Koin module (ADR 0002): the Settings destination's ViewModel and the helpers its pages use. */
val settingsModule: Module = module {
    // why: the background scope, the clock and the IO dispatcher are qualified definitions, which viewModelOf cannot tell apart
    viewModel {
        SettingsViewModel(
            prefs = get(),
            feed = get(),
            streams = get(),
            browse = get(),
            channels = get(),
            gatekeeper = get(),
            backup = get(),
            groups = get(),
            subscriptions = get(),
            extensions = get(),
            history = get(),
            tunnel = get(),
            trackerLogin = get(),
            device = get(),
            networkPreferences = get(),
            tunnelProviders = TunnelProviders(get(), get(), get(Clock)),
            lockSecrets = get(),
            background = get(BackgroundScope),
            clock = get(Clock),
            ioDispatcher = get(IoDispatcher),
        )
    }
}
