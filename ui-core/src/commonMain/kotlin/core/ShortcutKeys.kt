package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FixedShortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeyCombo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutGroup
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_bookmark
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_browse
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_close_window
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_fraction
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_frame_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_frame_previous
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_fullscreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_group_app
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_group_navigation
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_group_playback
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_group_seeking
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_group_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_group_windows
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_help
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_leave
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_library
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_lock
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_miniplayer
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_mute
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_pip
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_previous
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_quit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_refresh
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_screenshot
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_search
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_seek_back10
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_seek_back5
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_seek_forward10
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_seek_forward5
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_sfw
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_speed_down
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_speed_up
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_stats
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_subtitles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_theater
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_volume_down
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_volume_up
import org.jetbrains.compose.resources.StringResource

/** The keys in effect; `App` provides the user's. */
val LocalKeymap = staticCompositionLocalOf { Keymap.Default }

/**
 * True while Settings › Appearance & accessibility › Keyboard shortcuts waits for a key to record.
 * why: the window, the app and the search field all act on key presses before the recorder sees them, so each stands down while this is set.
 */
object KeyRecording {
    var active by mutableStateOf(false)
}

val Shortcut.label: StringResource get() = when (this) {
    Shortcut.Quit -> CoreRes.string.shortcuts_quit
    Shortcut.CloseWindow -> CoreRes.string.shortcuts_close_window
    Shortcut.OpenSettings -> CoreRes.string.shortcuts_settings
    Shortcut.ShowShortcuts -> CoreRes.string.shortcuts_help
    Shortcut.ToggleSfw -> CoreRes.string.shortcuts_sfw
    Shortcut.GoFeed -> CoreRes.string.shortcuts_feed
    Shortcut.GoLibrary -> CoreRes.string.shortcuts_library
    Shortcut.GoBrowse -> CoreRes.string.shortcuts_browse
    Shortcut.RefreshFeed -> CoreRes.string.shortcuts_refresh
    Shortcut.TogglePictureInPicture -> CoreRes.string.shortcuts_pip
    Shortcut.ToggleMiniPlayer -> CoreRes.string.shortcuts_miniplayer
    Shortcut.TogglePlay -> CoreRes.string.shortcuts_play
    Shortcut.ToggleMute -> CoreRes.string.shortcuts_mute
    Shortcut.VolumeUp -> CoreRes.string.shortcuts_volume_up
    Shortcut.VolumeDown -> CoreRes.string.shortcuts_volume_down
    Shortcut.SpeedDown -> CoreRes.string.shortcuts_speed_down
    Shortcut.SpeedUp -> CoreRes.string.shortcuts_speed_up
    Shortcut.Next -> CoreRes.string.shortcuts_next
    Shortcut.Previous -> CoreRes.string.shortcuts_previous
    Shortcut.SeekBack10 -> CoreRes.string.shortcuts_seek_back10
    Shortcut.SeekForward10 -> CoreRes.string.shortcuts_seek_forward10
    Shortcut.SeekBack5 -> CoreRes.string.shortcuts_seek_back5
    Shortcut.SeekForward5 -> CoreRes.string.shortcuts_seek_forward5
    Shortcut.FramePrevious -> CoreRes.string.shortcuts_frame_previous
    Shortcut.FrameNext -> CoreRes.string.shortcuts_frame_next
    Shortcut.ToggleFullscreen -> CoreRes.string.shortcuts_fullscreen
    Shortcut.ToggleTheater -> CoreRes.string.shortcuts_theater
    Shortcut.ToggleSubtitles -> CoreRes.string.shortcuts_subtitles
    Shortcut.ToggleStats -> CoreRes.string.shortcuts_stats
    Shortcut.AddBookmark -> CoreRes.string.shortcuts_bookmark
    Shortcut.Screenshot -> CoreRes.string.shortcuts_screenshot
}

val FixedShortcut.label: StringResource get() = when (this) {
    FixedShortcut.Search -> CoreRes.string.shortcuts_search
    FixedShortcut.Lock -> CoreRes.string.shortcuts_lock
    FixedShortcut.Leave -> CoreRes.string.shortcuts_leave
    FixedShortcut.JumpTo -> CoreRes.string.shortcuts_fraction
}

/** The list a fixed key shows under. */
val FixedShortcut.group: ShortcutGroup get() = when (this) {
    FixedShortcut.Search -> ShortcutGroup.Navigation
    FixedShortcut.Lock -> ShortcutGroup.App
    FixedShortcut.Leave -> ShortcutGroup.View
    FixedShortcut.JumpTo -> ShortcutGroup.Seeking
}

val ShortcutGroup.title: StringResource get() = when (this) {
    ShortcutGroup.App -> CoreRes.string.shortcuts_group_app
    ShortcutGroup.Navigation -> CoreRes.string.shortcuts_group_navigation
    ShortcutGroup.Windows -> CoreRes.string.shortcuts_group_windows
    ShortcutGroup.Playback -> CoreRes.string.shortcuts_group_playback
    ShortcutGroup.Seeking -> CoreRes.string.shortcuts_group_seeking
    ShortcutGroup.View -> CoreRes.string.shortcuts_group_view
}

/** The caps of [this] as they read on a keyboard: "Ctrl", "Shift", "P". */
fun KeyCombo.caps(): List<String> = listOfNotNull(
    "Ctrl".takeIf { ctrl },
    "Alt".takeIf { alt },
    "Shift".takeIf { shift },
    when (key) {
        "left" -> "←"
        "right" -> "→"
        "up" -> "↑"
        "down" -> "↓"
        "pageup" -> "PgUp"
        "pagedown" -> "PgDn"
        "delete" -> "Del"
        else -> key.replaceFirstChar { it.uppercase() }.let { if (isFunctionKey) it.uppercase() else it }
    },
)

/** "Ctrl+Shift+P". */
fun KeyCombo.text(): String = caps().joinToString("+")

/** What a fixed key shows as: "0-9" for the digit jumps. */
fun FixedShortcut.text(): String = if (this == FixedShortcut.JumpTo) "0-9" else keys.joinToString(", ") { it.text() }
