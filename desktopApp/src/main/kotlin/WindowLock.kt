package io.gitlab.marcosfariasdev.tyba.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyRecording
import java.awt.Window
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener

// why: ADR 0012, away is the window minimised or unfocused; focus moving to one of our own dialogs is not away
@Composable
internal fun LockOnLeave(window: Window, lock: AppLock) = DisposableEffect(window, lock) {
    val listener = object : WindowFocusListener {
        override fun windowGainedFocus(e: WindowEvent) = lock.back()
        override fun windowLostFocus(e: WindowEvent) {
            if (generateSequence(e.oppositeWindow) { it.owner }.none { it == window }) lock.away()
        }
    }
    window.addWindowFocusListener(listener)
    onDispose { window.removeWindowFocusListener(listener) }
}

// why: while the lock is off Ctrl+L passes on to the focused field
internal fun lockShortcut(lock: AppLock, e: KeyEvent): Boolean {
    if (KeyRecording.active || e.type != KeyEventType.KeyDown || !e.isCtrlPressed || e.key != Key.L || !lock.enabled.value) return false
    lock.lockNow()
    return true
}
