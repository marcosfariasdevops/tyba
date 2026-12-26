package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadsRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ManagerDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Downloads' Koin module (ADR 0002): its ViewModel, with the SavedStateHandle Koin hands each destination. */
val downloadsModule: Module = module {
    // why: factories, so a graph started again over another DownloadManager and PrefStore (each test's) never keeps the last ones
    factory<DownloadsRepository> { ManagerDownloads(get<DownloadManager>()) }
    factory<ArchiveCap> { ArchiveCap { get<PrefStore>().pref(ArchiveCapPref) } }
    viewModel { DownloadsViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(DefaultDispatcher)) }
}
