package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.desktop.shots.ShotsPlatform
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguagesUseCase
import io.gitlab.marcosfariasdev.tyba.testing.AppFixture
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import okio.Path
import org.koin.dsl.koinApplication
import kotlin.test.Test
import kotlin.test.assertSame

/** The desktop test app module resolves what [io.gitlab.marcosfariasdev.tyba.sharedui.App] takes from Koin (ADR 0002). */
class TestAppModuleTest {
    @Test
    fun desktopTestAppModuleResolvesAppDependencies() = runBlocking<Unit> {
        val fixture = AppFixture()
        val graph = fixture.graph
        val player = PlayerUi(graph.watchTogether, fixture.controller, ShotsPlatform(), fixture.downloads)
        val koin = koinApplication { modules(desktopTestAppModule(graph, player)) }.koin
        try {
            assertSame(player, koin.get<PlayerUi>())
            koin.get<AppStartup>()
            koin.get<NetworkPolicy>()
            koin.get<AppNetwork>()
            koin.get<LockSecrets>()
            assertSame(graph.clock, koin.get<() -> Long>(Clock))
            koin.get<Path>(CacheDir)
            koin.get<CoroutineScope>(BackgroundScope)
            koin.get<CoroutineDispatcher>(IoDispatcher)
            koin.get<CoroutineDispatcher>(DefaultDispatcher)
            koin.get<LocalBookRepository>()
            koin.get<TitleLanguagesUseCase>()
            koin.get<Any>(Class.forName("io.gitlab.marcosfariasdev.tyba.sharedui.AppViewModel").kotlin)
        } finally {
            koin.close()
            fixture.close()
        }
    }
}
