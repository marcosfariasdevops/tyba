package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.FakeSecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVault
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import kotlinx.coroutines.CoroutineScope
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.verify
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The desktop's platform module declares every type the shared modules take from it (ADR 0002), checked without opening anything. */
class DesktopModuleTest {
    // why: Koin still marks verify() experimental; it is the static check koin-test offers in place of the removed checkModules
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun thePlatformModuleCompletesTheSharedOnes() {
        module { includes(listOf(desktopModule(CoroutineScope(EmptyCoroutineContext), "test", vault = { null }) { null }) + sharedLogicModules + uiModule) }.verify(
            // why: the plain values the definitions supply themselves, not from the graph: Library's db (openLibrary opens it),
            // DesktopPlayerPlatform's window (the `() -> WindowState?` main hands desktopModule) and TrackerConfig's clients (from the
            // build's ids) and loopback (the literal true). DownloadManager, PlayerController and PlayerUi take only graph types, the
            // interface definitions have no constructor, and parameters with defaults are skipped.
            extraTypes = listOf(TybaDatabase::class, Function0::class, TrackerClient::class, Boolean::class),
        )
    }

    @Test
    fun theVaultIsBoundOnlyWhereThePlatformHasOne() {
        val vault = FakeSecretVault()
        val bound = koinApplication { modules(desktopModule(CoroutineScope(EmptyCoroutineContext), "test", vault = { vault }) { null }) }.koin
        assertSame(vault, bound.get<SecretVault>())
        val none = koinApplication { modules(desktopModule(CoroutineScope(EmptyCoroutineContext), "test", vault = { null }) { null }) }.koin
        assertNull(none.getOrNull<SecretVault>())
    }
}
