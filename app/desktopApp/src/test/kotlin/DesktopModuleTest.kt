package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramClient
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import io.gitlab.marcosfariasdev.tyba.sharedui.uiParameterTypes
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import okio.FileSystem
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.verify
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The desktop's platform module declares every type the shared modules take from it (ADR 0002), checked without opening anything. */
class DesktopModuleTest {
    // why: Koin still marks verify() experimental; it is the static check koin-test offers in place of the removed checkModules
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun thePlatformModuleCompletesTheSharedOnes() {
        module { includes(listOf(desktopModule(CoroutineScope(EmptyCoroutineContext), { "test" }, vault = { null }) { null }) + sharedLogicModules + uiModule) }.verify(
            // why: the plain values the definitions supply themselves, not from the graph: the HttpClient's engine (AppNetwork.httpClient
            // picks it), DesktopPlayerPlatform's window (the `() -> WindowState?` main hands desktopModule), Torrents' file system, and TelegramHost's
            // clients and device (a suspend function, so a Function1), and PlayerParts' content gate (a Flow of ContentGatekeeper). DownloadManager,
            // PlayerController and PlayerUi take only graph types, the interface definitions have no constructor, and parameters with defaults are skipped.
            // uiParameterTypes are what the shared destinations pass to Koin.
            extraTypes = listOf(HttpClientEngine::class, Function0::class, FileSystem::class, TelegramClient.Factory::class, Function1::class, Flow::class) + uiParameterTypes,
        )
    }

    @Test
    fun theLockAsksForAPinOfTheApp() {
        val koin = koinApplication { modules(desktopModule(CoroutineScope(EmptyCoroutineContext), { "test" }, vault = { null }) { null }) }.koin
        assertEquals(LockCheck.SECRET, koin.get<LockCheck>())
    }

    @Test
    fun theVaultIsBoundOnlyWhereThePlatformHasOne() {
        val vault = FakeSecretVault()
        val bound = koinApplication { modules(desktopModule(CoroutineScope(EmptyCoroutineContext), { "test" }, vault = { vault }) { null }) }.koin
        assertSame(vault, bound.get<SecretVault>())
        val none = koinApplication { modules(desktopModule(CoroutineScope(EmptyCoroutineContext), { "test" }, vault = { null }) { null }) }.koin
        assertNull(none.getOrNull<SecretVault>())
    }
}
