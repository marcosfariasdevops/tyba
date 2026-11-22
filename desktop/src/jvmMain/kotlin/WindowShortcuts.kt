package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.ui.input.key.KeyEvent
import io.gitlab.marcosfariasdev.tyba.core.player.AppShortcut
import io.gitlab.marcosfariasdev.tyba.core.player.Keymap
import io.gitlab.marcosfariasdev.tyba.ui.KeyRecording
import io.gitlab.marcosfariasdev.tyba.ui.appShortcut

/** The shortcuts only the window can act on; the rest are the app's, in `App`. Plain keys are not handled here, so text fields keep them. */
internal fun windowShortcut(e: KeyEvent, keymap: Keymap, quit: () -> Unit, close: () -> Unit, refresh: () -> Unit, togglePip: () -> Unit): Boolean {
    if (KeyRecording.active) return false
    when (e.appShortcut(typing = true, keymap)) {
        AppShortcut.Quit -> quit()
        AppShortcut.CloseWindow -> close()
        AppShortcut.RefreshFeed -> refresh()
        AppShortcut.TogglePictureInPicture -> togglePip()
        else -> return false
    }
    return true
}
