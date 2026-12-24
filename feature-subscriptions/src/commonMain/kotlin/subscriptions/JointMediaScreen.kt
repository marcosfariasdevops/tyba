package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarKind
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CoverViewer
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JointMediaRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LoadingBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaGrid
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RefreshBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBarScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/** The media of all the channels chosen in one source as one list by day (docs/ui.md), from [viewModel]; an item's tap goes to [onPlay]. */
@Composable
fun JointMediaScreen(route: JointMediaRoute, onPlay: (PlayItem) -> Unit, onBack: () -> Unit, viewModel: JointMediaViewModel = koinViewModel(parameters = jointMediaParameters(route))) {
    val state by viewModel.media.state.collectAsStateWithLifecycle()
    val nav = LocalShell.current.nav
    val mediaLayout = rememberPref(koinInject<PrefStore>(), MediaLayoutPref)
    var picture by remember { mutableStateOf<MediaPiece?>(null) }
    val events = ChannelMediaEvents(viewModel.menu, viewModel.links, onPlay, { picture = it }, mediaLayout::set, nav::openDownloads, viewModel::turnSfwOff) { channel -> nav.openChannel(channel.route(route.source)) }
    val view = rememberMediaView(route.source, null, viewModel.media, mediaLayout.value, LocalContentGate.current, null, events)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = mediaGridLayout(maxWidth)
        val scroll = rememberBarScroll(BarKind.Small)
        Column(Modifier.fillMaxSize().barScroll(scroll)) {
            AppBar(sourceLabel(route.source, emptyList()), onBack = onBack, scroll = scroll)
            LoadingBar(state.loading)
            RefreshBox(state.loading && !state.loadingMore && state.posts != null, viewModel.media::refresh) { MediaGrid(layout) { channelMedia(view, layout) } }
        }
    }
    picture?.let { shown -> PictureViewer(shown, route.source) { picture = null } }
}

/** The page of this channel of [source]. */
fun MediaChannel.route(source: String): ChannelRoute = ChannelRoute(source, id, name, avatar)

/** [shown], a picture of [source], over the page. */
@Composable
fun PictureViewer(shown: MediaPiece, source: String, onClose: () -> Unit) = CoverViewer((shown.picture ?: shown.thumbnail)?.let { sourceImageModel(LocalPlatformContext.current, it, source) }, shown.title, null, null, onClose)
