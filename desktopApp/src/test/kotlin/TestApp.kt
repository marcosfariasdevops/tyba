package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.devicesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyModule
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
<<<<<<< HEAD
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.subscriptionsModule
=======
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchModule
>>>>>>> origin/milestone/10-kmp-conventions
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
<<<<<<< HEAD
                    includes(historyModule, subscriptionsModule)
=======
                    includes(historyModule, devicesModule, watchModule)
>>>>>>> origin/milestone/10-kmp-conventions
                    single { library }
                    single<HistoryRepository> { library.history }
                    single<SubscriptionRepository> { library.subscriptions }
                    single<GroupRepository> { library.groups }
                    single<FeedRepository> { library.feed }
                    single<ChannelRepository> { library.channels }
                    single<MediaLinkRepository> { library.mediaLinkRepository }
                    single { library.prefs }
                    single { player }
                    single { TrackerConfig(null, null, loopback = false) }
                },
            )
        }
    }
    KoinIsolatedContext(koin) { App(desktop = desktop) }
}
