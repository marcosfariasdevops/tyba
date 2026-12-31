package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

/**
 * The shared use cases (ADR 0002, docs/ui.md): what every destination's ViewModel builds its items' state from and handles their events with.
 * Each is a factory over the repositories, which hold the state, except the session's title languages.
 */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance (TitleLanguagesUseCase) in the module's definition, and each test builds a graph
val coreUiModule: Module get() = module {
    factoryOf(::ItemStatusUseCase)
    factory { ItemActions(get(), get(), get(), get(), get(), get(), get()) }
    factoryOf(::LinkTrustUseCase)
    factoryOf(::ContentGateUseCase)
    factoryOf(::LayoutDensityUseCase)
    factoryOf(::InstalledSourcesUseCase)
    factoryOf(::WaitingWorksUseCase)
    factoryOf(::TitlesChangesUseCase)
    factoryOf(::SearchKeysUseCase)
    factoryOf(::WorkArtUseCase)
    // why: TitleLanguagesUseCase takes the source reads as interfaces so its tests pass fakes; the app answers them from SourceCalls
    single<LocalizedTextFetcher> {
        val calls = get<SourceCalls>()
        LocalizedTextFetcher { source, itemId, language -> calls.localizedText(source, itemId, language) }
    }
    single<CachedVariantsFetcher> {
        val calls = get<SourceCalls>()
        CachedVariantsFetcher { source, itemId, kind -> calls.cachedVariants(source, itemId, kind) }
    }
    single<SeriesLocalizedTextFetcher> {
        val calls = get<SourceCalls>()
        SeriesLocalizedTextFetcher { source, seriesId, language -> calls.localizedSeriesText(source, seriesId, language) }
    }
    // why: one instance keeps the session's title language picks across detail pages (ADR 0026); nothing persists them
    single { TitleLanguagesUseCase(get(), get(), get()) }
}
