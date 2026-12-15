package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListOpening
import io.gitlab.marcosfariasdev.tyba.sharedui.medialink.MediaLinkRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.playlists.SmartEditorStart
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderOpen
import io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.tag.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.uiModule
import io.ktor.client.engine.HttpClientEngine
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
        module { includes(listOf(desktopModule(CoroutineScope(EmptyCoroutineContext), { "test" }) { null }) + sharedLogicModules + uiModule) }.verify(
            // why: the plain values the definitions supply themselves, not from the graph: the HttpClient's engine (appHttpClient
            // picks it), DesktopPlayerPlatform's window (the `() -> WindowState?` main hands desktopModule) and TrackerConfig's clients
            // (from the build's ids) and loopback (the literal true). DownloadManager,
            // PlayerController and PlayerUi take only graph types, the interface definitions have no constructor, and parameters with defaults are skipped.
            // SavedStateHandle comes from the destination's back stack entry when koinViewModel builds a ViewModel, and a pushed page's route
            // (ChannelRoute, SeriesRoute, ...) is the parameter its destination passes.
            // why: SmartEditorStart and PlayItem are the parameters the smart playlist editor's and the save-to-playlist picker's destinations
            // pass to Koin, like ReaderOpen the comic reader's and ChannelListOpening the channel list's
            extraTypes = listOf(
                HttpClientEngine::class, Function0::class, TrackerClient::class, Boolean::class, SavedStateHandle::class, SmartEditorStart::class, PlayItem::class, ReaderOpen::class, ChannelListOpening::class,
                ChannelRoute::class, SeriesRoute::class, MediaLinkRoute::class, RemotePlaylistRoute::class, TagRoute::class,
            ),
        )
    }
}
