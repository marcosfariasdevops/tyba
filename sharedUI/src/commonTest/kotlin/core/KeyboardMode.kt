package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager

/**
 * Switches a test to keyboard input mode, as a key press does on a device. The Android host starts in touch mode, and a click puts Compose in touch mode, where a button or chip takes no focus, so focus returning to
 * the filter action and Delete or Backspace on a focused chip (keyboard behaviour) need keyboard mode; after [use], act with semantics
 * actions or keys, since another click returns to touch mode.
 */
internal class KeyboardMode {
    private var manager: InputModeManager? = null

    /** Call inside setContent to reach the window's input mode. */
    @Composable
    fun Capture() {
        manager = LocalInputModeManager.current
    }

    @OptIn(ExperimentalComposeUiApi::class)
    fun use() {
        val modes = checkNotNull(manager) { "KeyboardMode.Capture() was not composed" }
        check(modes.requestInputMode(InputMode.Keyboard)) { "keyboard input mode refused" }
    }
}
