package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.AppScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.player.VideoDim
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.core.module.Module
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.verify
import kotlin.test.Test
import kotlin.test.assertSame

/** The shared Koin modules resolve over what a platform module provides, here the fakes from :testing (ADR 0002). */
class KoinModulesTest {
    // why: stands in for androidModule and desktopModule, the one place each platform builds these
    private fun platformFakes(f: AppFixture, scope: CoroutineScope): Module = module {
        single { f.library }
        single<PlayerEngine> { f.engine }
        single<DownloadHost> { FakeDownloadHost() }
        single<PlayerPlatform> { TestPlatform(get(), VideoDim()) }
        single<CoroutineScope>(AppScope) { scope }
    }

    // why: Koin still marks verify() experimental; it is the static check koin-test offers in place of the removed checkModules
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun everyConstructorDependencyIsDeclared() {
        module { includes(sharedLogicModules + uiModule) }.verify(
            extraTypes = listOf(Library::class, PlayerEngine::class, DownloadHost::class, PlayerPlatform::class, CoroutineScope::class),
        )
    }

    @Test fun theGraphResolvesOverThePlatformFakes() = runTest {
        val f = testFixture()
        val koin = koinApplication { modules(sharedLogicModules + uiModule + platformFakes(f, backgroundScope)) }.koin
        try {
            val ui = koin.get<PlayerUi>()
            assertSame(f.library, ui.library)
            assertSame(koin.get<PlayerController>(), ui.controller)
            assertSame(koin.get<DownloadManager>(), ui.downloads)
            assertSame(f.engine, ui.controller.engine)
            assertSame(f.library.history, koin.get<HistoryRepository>())
            assertSame(f.library.groups, koin.get<GroupRepository>())
            assertSame(f.library.subscriptions, koin.get<SubscriptionRepository>())
            assertSame(f.library.feed, koin.get<FeedRepository>())
            assertSame(f.library.browse, koin.get<BrowseRepository>())
        } finally {
            koin.close()
            f.close()
        }
    }

    @Test fun aTestModuleOverridesADefinition() = runTest {
        val f = testFixture()
        val own = DownloadManager(f.library, FakeDownloadHost())
        val koin = koinApplication { modules(sharedLogicModules + uiModule + platformFakes(f, backgroundScope) + module { single { own } }) }.koin
        try {
            assertSame(own, koin.get<PlayerUi>().downloads)
        } finally {
            koin.close()
            f.close()
        }
    }
}
