package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.input.key.KeyEvent
import io.gitlab.marcosfariasdev.tyba.core.player.AppShortcut
import io.gitlab.marcosfariasdev.tyba.ui.appShortcut

/** The shortcuts only the window can act on; the rest are the app's, in `App`. Plain keys are not handled here, so text fields keep them. */
internal fun windowShortcut(e: KeyEvent, quit: () -> Unit, close: () -> Unit, refresh: () -> Unit, togglePip: () -> Unit): Boolean {
    when (e.appShortcut(typing = true)) {
        AppShortcut.Quit -> quit()
        AppShortcut.CloseWindow -> close()
        AppShortcut.RefreshFeed -> refresh()
        AppShortcut.TogglePictureInPicture -> togglePip()
        else -> return false
    }
    return true
}
