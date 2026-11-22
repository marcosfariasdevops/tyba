# 0044: Fullscreen gestures by thirds, and app-only or system levels

Status: accepted, 2026-11-22. Issue #103.

## Context
In fullscreen the right half of the video set the volume and the left half swiped down to leave fullscreen. Users asked for a brightness drag, as most mobile players have, and a swipe down outside fullscreen to shrink the player to the mini-player. Some users want the drags to move the phone's own volume and brightness, others want the player to keep them to itself.

## Decision
- **Thirds in fullscreen.** Left third: brightness. Middle third: swipe down leaves fullscreen. Right third: volume. Each is its own switch in Settings › Playback › Gestures, and a third whose gesture is off does nothing. Double-tap seek keeps its halves.
- **Swipe down outside fullscreen** collapses the player to the mini-player (`SWIPE_DOWN_MINIMIZE`, on by default). Swipe up still enters fullscreen.
- **A level bar** shows while dragging, on the side away from the finger.
- **App only or system, on Android** (`device.player.systemVolume`, `device.player.systemBrightness`, both off by default). Volume, app only: the player's volume. Volume, system: the stream volume (`STREAM_MUSIC`), with the player at 100%. Brightness, app only: the activity window's brightness while the expanded player shows, kept in memory for the session and reset to the system's when the player goes. Brightness, system: `Settings.System.SCREEN_BRIGHTNESS`, which needs `WRITE_SETTINGS`; the app asks for it with `ACTION_MANAGE_WRITE_SETTINGS` when the user picks System, and behaves as app only until it is granted.
- **The desktop dims the video.** It cannot set the screen brightness portably, so the drag lays a black overlay over the video (never brighter), kept for the session. The toggles are hidden there, and the brightness row's help says so.
- These sit behind `PlayerPlatform.levels`, so the shared UI holds no Android code.

## Alternatives
- **Halves with brightness on the left swipe.** Swipe down to leave fullscreen would then clash with a downward brightness drag.
- **Always system.** It needs a special permission for brightness and changes the whole phone for one video.
- **Turning auto-brightness off for System.** It would change a second setting the user did not pick; the write may be overridden while auto-brightness is on.

## Consequences
- `WRITE_SETTINGS` is in the manifest; nobody is asked for it unless they pick System brightness.
- With auto-brightness on, some devices adjust the written value again.
