package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.core.player.*
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import java.io.File
import java.nio.file.Files

/** Shared by every ui test: an in-memory library, a fake player and the locals the screens read. */
internal fun testLibrary(): Library =
    Library(Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(), scope = CoroutineScope(Dispatchers.Unconfined))

internal class FakeEngine : PlayerEngine {
    override val state: StateFlow<EngineState> = MutableStateFlow(EngineState())
    override val events = emptyFlow<EngineEvent>()
    override fun load(source: MediaSource) {}
    override fun play() {}
    override fun pause() {}
    override fun stop() {}
    override fun seekTo(millis: Long) {}
    override fun seekToLiveEdge() {}
    override fun setSpeed(speed: Float) {}
    override fun setVolume(volume: Float) {}
    override fun setMuted(muted: Boolean) {}
    override fun setMaxHeight(height: Int?) {}
    override fun selectAudio(trackId: String) {}
    override fun selectSubtitle(trackId: String?) {}
    override fun frameStep(forward: Boolean) {}
    override fun setQueueNavigation(hasPrevious: Boolean, hasNext: Boolean) {}
    override fun release() {}
}

private class FakePlatform : PlayerPlatform {
    override val engine: PlayerEngine = FakeEngine()
    @Composable override fun VideoSurface(modifier: Modifier) { Box(modifier.background(Color(0xFF101014))) }
    override val fullscreen: StateFlow<Boolean> = MutableStateFlow(false)
    override fun setFullscreen(on: Boolean) {}
    override val inPictureInPicture: StateFlow<Boolean> = MutableStateFlow(false)
    override suspend fun screenshot(): String? = null
}

internal class FakeHost : DownloadHost {
    private val dir = Files.createTempDirectory("tyba-test-dl").toString()
    override fun locations() = listOf(DownloadLocation(dir))
    override fun unmetered() = true
    override val muxExtension = "mkv"
    override val supportsManifests = true
    override suspend fun mux(video: File, audio: File, out: File) {}
    override suspend fun fetchManifest(url: String, headers: Map<String, String>, maxHeight: Int?, audioOnly: Boolean, out: File, onProgress: (Long) -> Unit) {}
}

internal fun testPlayerUi(library: Library): PlayerUi {
    val platform = FakePlatform()
    return PlayerUi(library, PlayerController(library, platform.engine, CoroutineScope(Dispatchers.Unconfined)), platform, DownloadManager(library, FakeHost()))
}

internal fun testShell(
    rail: Boolean = false,
    wide: Boolean = false,
    topNav: Boolean = false,
    reselected: MutableSharedFlow<String> = MutableSharedFlow(extraBufferCapacity = 1),
    openChannel: (ChannelRoute) -> Unit = {},
): Shell = Shell(rail = rail, wide = wide, openSettings = {}, openChannel = openChannel, reselectedRoutes = reselected, topNav = topNav)

@Composable
internal fun TestHost(
    library: Library,
    accessibility: Accessibility = Accessibility(),
    shell: Shell = testShell(),
    desktop: Boolean = false,
    content: @Composable () -> Unit,
) = TybaTheme(accessibility) {
    val player = remember(library) { testPlayerUi(library) }
    CompositionLocalProvider(
        LocalPlayerUi provides player,
        LocalNotices provides Notices(SnackbarHostState(), rememberCoroutineScope()),
        LocalDesktop provides desktop,
        LocalShell provides shell,
    ) { Surface { content() } }
}
