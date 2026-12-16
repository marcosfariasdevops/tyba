package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DesktopUi
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.devicesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.feedModule
import io.gitlab.marcosfariasdev.tyba.sharedui.history.historyModule
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.subscriptionsModule
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.updatesModule
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.watchModule
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module

/** [App] on an isolated Koin graph of [graph] and [player] (ADR 0002), for the shots and the journey; a build with no tracker clients. */
@Composable
internal fun TestApp(graph: TestGraph, player: PlayerUi, desktop: DesktopUi? = null) {
    val koin = remember(graph, player) {
        koinApplication {
            modules(
                module {
                    includes(historyModule, devicesModule, watchModule, feedModule, updatesModule, subscriptionsModule)
                    single<HistoryRepository> { graph.history }
                    single<SubscriptionRepository> { graph.subscriptions }
                    single<GroupRepository> { graph.groups }
                    single<FeedRepository> { graph.feed }
                    single<FeedHighlights> { graph.get() }
                    single<ChannelRepository> { graph.channels }
                    single<MediaLinkRepository> { graph.mediaLinkRepository }
                    single<UpdatesRepository> { graph.updates }
                    single { graph.prefs }
                    single { graph.network }
                    // why: sharedLogic's syncModule and watchModule, which this graph leaves out
                    single { graph.deviceSync }
                    single { graph.watchTogether }
                    single { player }
                    single { graph.startup }
                    single { TrackerConfig(null, null, loopback = false) }
                },
            )
        }
    }
    KoinIsolatedContext(koin) { App(desktop = desktop) }
}
