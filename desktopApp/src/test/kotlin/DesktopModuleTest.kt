package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import kotlinx.coroutines.CoroutineScope
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.test.verify.verify
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test

/** The desktop's platform module declares every type the shared modules take from it (ADR 0002), checked without opening anything. */
class DesktopModuleTest {
    // why: Koin still marks verify() experimental; it is the static check koin-test offers in place of the removed checkModules
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun thePlatformModuleCompletesTheSharedOnes() {
        module { includes(listOf(desktopModule(CoroutineScope(EmptyCoroutineContext), "test") { null }) + sharedLogicModules + uiModule) }.verify(
            // why: built inside a definition (the database by openLibrary, the clients from the build's ids) or a plain value, not taken from the graph
            extraTypes = listOf(TybaDatabase::class, TrackerClient::class, CoroutineScope::class, Function0::class),
        )
    }
}
