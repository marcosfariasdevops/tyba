# 0145: Audio keeps playing under the readers

Status: accepted, 2026-12-01. Issue #503. Changes [0069](0069-image-sources-and-the-reader.md) and [0124](0124-books-and-the-epub-reader.md), which paused playback when a reader opened.

## Context
The comic reader (0069) and the book reader (0124) cover the whole app, and opening one paused whatever played, so nothing ran unseen under a full-screen page. Many people read manga or a book to music, a podcast or an audiobook, and had to choose one or the other.

## Decision
- **Playback goes on.** Opening a reader no longer pauses. What plays keeps playing, with its media notification and tray controls. Any audio pairs with any reader, an audiobook with a manga included. The reader's progress and the playback's progress stay separate.
- **A video plays as audio only** while a reader covers it, since its picture would play unseen. It gets its picture back when the reader closes or the full player opens over it. The switch is not remembered: an item already audio only stays so, and the audio-only setting for the next items is untouched.
- **A floating toolbar over the page.** While something plays, both readers show an M3 floating toolbar at the bottom end: the cover in a ring that fills with the position (a tap opens the full player, whose back button returns to the same page), play or pause, and next. There is no close button; stopping is in the notification, the tray and the full player. It sits above the reader's bottom bar while the bars show, and above the page chip while they are hidden. Taps on it never turn a page.
- **Tucking it away.** Dragging the toolbar sideways tucks it into half a cover bubble on that edge; a tap on the bubble brings it back. The choice (shown, tucked at the start, tucked at the end) is one device setting, `device.reader.player`, shared by both readers and kept out of backups. On desktop, the mini-player shortcut (Ctrl+Shift+M) tucks and restores it while a reader is open.
- **The full player over a reader** draws above the reader, and back closes only the player.
- Volume-key paging, where it is on, keeps the volume keys; nothing changes while audio plays.

## Consequences
- The screen stays on while a reader is open, as before; playback no longer stops when a chapter opens, so a reader left open keeps playing until the queue ends.
- Starting something new to play from inside a reader is not part of this.

## Alternatives
- **A card with title and creator** (the floating mini-player in small): reads as content rather than a control, and covers more of the page.
- **A strip docked above the bottom bar that turns into a bubble while reading**: changes form as the bars come and go, and the bubble reads as a FAB, which M3 keeps for the screen's main action.
- **Pausing as before, with a setting to keep playing**: the setting would be on for nearly everyone who reads to music.
