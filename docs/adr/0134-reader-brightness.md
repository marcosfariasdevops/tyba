# 0134: Reader brightness is Levels' session level, not a reader setting

Status: accepted, 2026-11-30. Issue #474. Builds on [0044](0044-player-gesture-levels.md) and [0133](0133-reader-tier-b.md), which left the screen brightness of the reader to this issue.

## Context
[0133](0133-reader-tier-b.md) added "Dim", a black layer over the pages kept per work like every reader setting ([0104](0104-reader-settings-per-work.md)), and left the screen's brightness with Levels. Brightness is not a property of a work: it follows the room the user reads in, and a webtoon and a scanned volume read in the same one.

## Decision
- **The reader reuses Levels.** A "Brightness" slider in the Display tab of the reader sheet calls `Levels.setBrightness`, starting from `Levels.brightness`. App only or system follows the user's existing choice (`device.player.systemBrightness`, Settings > Playback > Gestures), so one setting decides it for the player and the reader.
- **It is not a pref.** It has no per-work value, no default in Settings > Reader and no row in the sync. The level is the session's, held in memory by Levels as for the player, and the next chapter, the next video and the next comic start at it.
- **Restored on leaving.** While a chapter is open the reader holds the session level (`Levels.playerShown(true, ...)`); when the reader goes, the screen's own comes back (`playerShown(false, ...)`). With the system brightness chosen and permitted, the system value was written on purpose and stays, as in the player.
- **The desktop dims the pages.** It cannot set the screen brightness portably, so `Levels.videoDim` lays the same black layer over the pages as over a video (never brighter, kept for the session). The slider stays and its hint says it only darkens the pages, so the control is the same on both platforms. It is independent of the Dim setting, which stays per work.
- **No drag gesture yet.** The player's brightness drag uses the left third in fullscreen, which is free there. In the reader that third is the tap zone, the vertical column's scroll and the paged mode's pan and swipe, so a drag would need a new arbitration with them. Parked.

## Alternatives
- **A per-work pref with a Settings default.** It would sync a device-specific level and make a work remember the lighting of the day it was read.
- **A persisted device pref.** Levels' app-only level is the session's by design ([0044](0044-player-gesture-levels.md)); restoring a saved level on start would hold the screen away from the system's with no sign of why.
- **Hide the control on the desktop.** The overlay is the same one the player uses and it is what a user in a dark room wants there.

## Consequences
- The slider lives only in the reader sheet; Settings gains no row.
- A level set in the reader also holds in the player on Android, since both read the same session level.
