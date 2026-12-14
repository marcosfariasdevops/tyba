package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviders
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Settings' Koin module (ADR 0002): the Settings destination's ViewModel and the helpers its pages use. */
val settingsModule: Module = module {
    // why: these helpers still take Library until their split goes on (#716); factories, so a graph started again over another Library (each test's) never keeps the last one's
    factory { NetworkPreferences(get<Library>()) }
    factory { TunnelProviders(get<Library>()) }
    factory { LockSecrets(get<Library>()) }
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
            tracking = get(),
            tunnel = get(),
            trackerLogin = get(),
            device = get(),
            networkPreferences = get(),
            tunnelProviders = get(),
            lockSecrets = get(),
            background = get(BackgroundScope),
            clock = get(Clock),
            ioDispatcher = get(IoDispatcher),
        )
    }
}
