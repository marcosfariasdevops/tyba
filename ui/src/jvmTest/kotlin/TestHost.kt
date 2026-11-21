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
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadHost
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.core.player.*
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.ui.player.Screenshots
import io.gitlab.marcosfariasdev.tyba.ui.player.WindowMode
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import java.io.File
import java.nio.file.Files

/** Shared by every ui test: an in-memory library, a fake player and the locals the screens read. */
internal fun testLibrary(db: TybaDatabase = testDatabase()): Library =
    io.gitlab.marcosfariasdev.tyba.core.library.testLibrary(db = db, clock = { System.currentTimeMillis() })

private class FakePlatform : PlayerPlatform {
    override val engine: PlayerEngine = FakeEngine()
    @Composable override fun VideoSurface(modifier: Modifier) { Box(modifier.background(Color(0xFF101014))) }
    override val windowMode: WindowMode = FakeWindowMode()
    override val screenshots = Screenshots { null }
}

internal class FakeWindowMode : WindowMode {
    private val _fullscreen = MutableStateFlow(false)
    override val fullscreen: StateFlow<Boolean> = _fullscreen
    override fun setFullscreen(on: Boolean) { _fullscreen.value = on }
    private val _pip = MutableStateFlow(false)
    override val inPictureInPicture: StateFlow<Boolean> = _pip
    override fun enterPictureInPicture() { _pip.value = true }
    override fun exitPictureInPicture() { _pip.value = false }
}

internal fun testPlayerUi(library: Library): PlayerUi {
    val platform = FakePlatform()
    return PlayerUi(library, PlayerController(library, platform.engine, CoroutineScope(Dispatchers.Unconfined)), platform, DownloadManager(library, FakeHost()))
}

internal fun testShell(
    rail: Boolean = false,
    wide: Boolean = false,
    topNav: Boolean = false,
    stack: ListStack = ListStack(),
    openChannel: (ChannelRoute) -> Unit = {},
): Shell {
    stack.onNavigate = { if (it is ChannelRoute) openChannel(it) }
    val layout = when { rail -> NavLayout.RAIL; topNav -> NavLayout.TOP; else -> NavLayout.BOTTOM }
    return Shell(Navigator(stack, PlayerSheet()::expanded).also { it.layout = layout }, layout, wide)
}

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
