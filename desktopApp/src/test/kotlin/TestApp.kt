package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.devicesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyModule
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchModule
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/** [App] on an isolated Koin graph of [library] and [player] (ADR 0002), for the shots and the journey; a build with no tracker clients. */
@Composable
internal fun TestApp(library: Library, player: PlayerUi, desktop: DesktopUi? = null) {
    val koin = remember(library, player) {
        koinApplication {
            modules(
                module {
                    includes(historyModule, devicesModule, watchModule)
                    single { library }
                    single<HistoryRepository> { library.history }
                    single { library.prefs }
                    // why: sharedLogic's syncModule and watchModule, which this graph leaves out
                    single { library.deviceSync }
                    single { library.watchTogether }
                    single { player }
                    single { library.startup }
                    single { TrackerConfig(null, null, loopback = false) }
                },
            )
        }
    }
    KoinIsolatedContext(koin) { App(desktop = desktop) }
}
