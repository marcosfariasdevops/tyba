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
import io.gitlab.marcosfariasdev.tyba.sharedui.App
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_bookmark
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_browse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_close_window
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_fraction
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_frame_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_frame_previous
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_fullscreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_group_app
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_group_navigation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_group_playback
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_group_seeking
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_group_view
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_group_windows
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_leave
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_lock
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_miniplayer
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_mute
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_pip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_play
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_previous
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_quit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_refresh
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_screenshot
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_seek_back10
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_seek_back5
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_seek_forward10
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_seek_forward5
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_sfw
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_speed_down
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_speed_up
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_stats
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_subtitles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_theater
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_volume_down
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_volume_up
import org.jetbrains.compose.resources.StringResource

/** The keys in effect; [App] provides the user's. */
internal val LocalKeymap = staticCompositionLocalOf { Keymap.Default }

/**
 * True while Settings › Keyboard shortcuts waits for a key to record.
 * why: the window, the app and the search field all act on key presses before the recorder sees them, so each stands down while this is set.
 */
object KeyRecording {
    var active by mutableStateOf(false)
}

internal val Shortcut.label: StringResource get() = when (this) {
    Shortcut.Quit -> Res.string.shortcuts_quit
    Shortcut.CloseWindow -> Res.string.shortcuts_close_window
    Shortcut.OpenSettings -> Res.string.shortcuts_settings
    Shortcut.ShowShortcuts -> Res.string.shortcuts_help
    Shortcut.ToggleSfw -> Res.string.shortcuts_sfw
    Shortcut.GoFeed -> Res.string.shortcuts_feed
    Shortcut.GoLibrary -> Res.string.shortcuts_library
    Shortcut.GoBrowse -> Res.string.shortcuts_browse
    Shortcut.RefreshFeed -> Res.string.shortcuts_refresh
    Shortcut.TogglePictureInPicture -> Res.string.shortcuts_pip
    Shortcut.ToggleMiniPlayer -> Res.string.shortcuts_miniplayer
    Shortcut.TogglePlay -> Res.string.shortcuts_play
    Shortcut.ToggleMute -> Res.string.shortcuts_mute
    Shortcut.VolumeUp -> Res.string.shortcuts_volume_up
    Shortcut.VolumeDown -> Res.string.shortcuts_volume_down
    Shortcut.SpeedDown -> Res.string.shortcuts_speed_down
    Shortcut.SpeedUp -> Res.string.shortcuts_speed_up
    Shortcut.Next -> Res.string.shortcuts_next
    Shortcut.Previous -> Res.string.shortcuts_previous
    Shortcut.SeekBack10 -> Res.string.shortcuts_seek_back10
    Shortcut.SeekForward10 -> Res.string.shortcuts_seek_forward10
    Shortcut.SeekBack5 -> Res.string.shortcuts_seek_back5
    Shortcut.SeekForward5 -> Res.string.shortcuts_seek_forward5
    Shortcut.FramePrevious -> Res.string.shortcuts_frame_previous
    Shortcut.FrameNext -> Res.string.shortcuts_frame_next
    Shortcut.ToggleFullscreen -> Res.string.shortcuts_fullscreen
    Shortcut.ToggleTheater -> Res.string.shortcuts_theater
    Shortcut.ToggleSubtitles -> Res.string.shortcuts_subtitles
    Shortcut.ToggleStats -> Res.string.shortcuts_stats
    Shortcut.AddBookmark -> Res.string.shortcuts_bookmark
    Shortcut.Screenshot -> Res.string.shortcuts_screenshot
}

internal val FixedShortcut.label: StringResource get() = when (this) {
    FixedShortcut.Search -> Res.string.shortcuts_search
    FixedShortcut.Lock -> Res.string.shortcuts_lock
    FixedShortcut.Leave -> Res.string.shortcuts_leave
    FixedShortcut.JumpTo -> Res.string.shortcuts_fraction
}

/** The list a fixed key shows under. */
internal val FixedShortcut.group: ShortcutGroup get() = when (this) {
    FixedShortcut.Search -> ShortcutGroup.Navigation
    FixedShortcut.Lock -> ShortcutGroup.App
    FixedShortcut.Leave -> ShortcutGroup.View
    FixedShortcut.JumpTo -> ShortcutGroup.Seeking
}

internal val ShortcutGroup.title: StringResource get() = when (this) {
    ShortcutGroup.App -> Res.string.shortcuts_group_app
    ShortcutGroup.Navigation -> Res.string.shortcuts_group_navigation
    ShortcutGroup.Windows -> Res.string.shortcuts_group_windows
    ShortcutGroup.Playback -> Res.string.shortcuts_group_playback
    ShortcutGroup.Seeking -> Res.string.shortcuts_group_seeking
    ShortcutGroup.View -> Res.string.shortcuts_group_view
}

/** The caps of [this] as they read on a keyboard: "Ctrl", "Shift", "P". */
internal fun KeyCombo.caps(): List<String> = listOfNotNull(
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
internal fun KeyCombo.text(): String = caps().joinToString("+")

/** What a fixed key shows as: "0-9" for the digit jumps. */
internal fun FixedShortcut.text(): String = if (this == FixedShortcut.JumpTo) "0-9" else keys.joinToString(", ") { it.text() }
