package io.gitlab.marcosfariasdev.tyba.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the window does when closed: [Quit] the app, [Minimize] it (no tray to hide to), or [Hide] it to the tray. */
enum class CloseAction { Quit, Minimize, Hide }

/** What the window and tray should look like now; [raise] counts requests to bring the window to the front, and [native] says the tray is a StatusNotifierItem rather than the AWT one. */
data class WindowShown(val visible: Boolean, val raise: Int, val native: Boolean, val trayAvailable: Boolean) {
    /** The tray icon only stands in for a hidden window. */
    val trayShown: Boolean get() = trayAvailable && !visible
}

/**
 * The close-to-tray state machine of the desktop window, with no AWT, D-Bus or Compose: events in, [state] out.
 * [closeMinimizes] is read when a close happens, so a preference that loads or changes after start is honoured (4087125).
 * [announced] and [markAnnounced] hold the one-time "still running in the tray" flag, and [notice] its text.
 */
class WindowVisibility(
    nativeTray: Boolean,
    private val awtTray: Boolean,
    private val closeMinimizes: StateFlow<Boolean>,
    private val announced: suspend () -> Boolean,
    private val markAnnounced: suspend () -> Unit,
    private val notice: suspend () -> Pair<String, String>,
) {
    private val shown = MutableStateFlow(WindowShown(visible = true, raise = 0, native = nativeTray, trayAvailable = nativeTray || awtTray))

    val state: StateFlow<WindowShown> = shown.asStateFlow()

    @Volatile var focused: Boolean = true

    /** Whether the user is looking at the window, so a notification would add nothing. */
    val looking: Boolean get() = shown.value.visible && focused

    /** A close request (button or shortcut); [CloseAction.Hide] has already hidden the window. */
    fun requestClose(): CloseAction {
        if (!closeMinimizes.value) return CloseAction.Quit
        // why: GNOME has no tray without an extension; there "minimize when closed" minimizes the window instead
        if (!shown.value.trayAvailable) return CloseAction.Minimize
        shown.update { it.copy(visible = false) }
        return CloseAction.Hide
    }

    /** A tray click or its Open item: the window shows, wherever it was. */
    fun show() = shown.update { it.copy(visible = true) }

    /** A notification or feed-open request: the window shows and comes to the front even when already visible. */
    fun raise() = shown.update { it.copy(visible = true, raise = it.raise + 1) }

    /** The StatusNotifierWatcher went away since start: the AWT tray takes over, or with none the window comes back and a later close minimizes rather than vanish. */
    fun nativeTrayLost() = shown.update { it.copy(native = false, trayAvailable = awtTray, visible = it.visible || !awtTray) }

    /** Runs [send] with the notice the first time only, across launches. */
    suspend fun announceOnce(send: (String, String) -> Unit) {
        if (announced()) return
        markAnnounced()
        val (title, body) = notice()
        send(title, body)
    }
}
