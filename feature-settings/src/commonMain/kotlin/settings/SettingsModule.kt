package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviders
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WaitingWorksUseCase
import kotlinx.coroutines.flow.map
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Settings' Koin module (ADR 0002): the ViewModels of the Settings destination, of a tracker's Client ID page and of the imports of another app's file and of a tracking service's lists, and the tunnel providers it signs in to. */
val settingsModule: Module = module {
    factory { TunnelProviders(get(), get(), get(Clock), get<AppNetwork>().outsideTunnelHttp) }
    includes(translationProviderModule, translationHistoryModule, translationHubModule)
    viewModel { VoiceTypingViewModel(get()) }
    viewModel { DeviceTranslationViewModel(get()) }
    viewModel { params -> TrackerKeyViewModel(params.get(), get(), get()) }
    viewModel { TrackerImportViewModel(get(), get(), get()) }
    viewModel { ForeignImportViewModel(get(), get<WaitingWorksUseCase>().works().map { works -> ToLinkCount(works.size, works.count { it.waiting.finds.isNotEmpty() }) }) }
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
            foreignImports = get(),
            groups = get(),
            subscriptions = get(),
            extensions = get(),
            history = get(),
            tunnel = get(),
            device = get(),
            networkPreferences = get(),
            tunnelProviders = get(),
            lockSecrets = get(),
            trackerSignIns = get(),
            downloads = get(),
            books = get(),
            platform = get(),
            torrents = get(),
            telegram = get(),
            background = get(BackgroundScope),
            clock = get(Clock),
            ioDispatcher = get(IoDispatcher),
        )
    }
}
