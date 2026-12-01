# 0139: Reader orientation lock and volume-key paging (Android)

Status: accepted, 2026-11-30. Issue #473. Builds on [0104](0104-reader-settings-per-work.md) and [0133](0133-reader-tier-b.md).

## Context
The reader follows the device's rotation, and its fullscreen leaves the orientation alone ([0133](0133-reader-tier-b.md)); the only code that sets an orientation is the player's fullscreen, which locks landscape. On a phone a reader wants to stay in portrait on the sofa and in landscape for a double-page scan, and to turn pages with the hardware keys, one-handed. Neither exists on the desktop, so both are Android only.

## Decision
- **Two settings, per work** ([0104](0104-reader-settings-per-work.md)): "Orientation" (`reader.orientation`: system, portrait, landscape) and "Volume keys" (`reader.volumeKeys`: off, down is next, up is next). Both default to the old behaviour (system, off). They sit in the Reading tab of the reader sheet and of Settings > Reader, and are left out of both on the desktop (`LocalDesktop`; the settings search marks them `androidOnly`).
- **Comic reader only.** The book reader ([0124](0124-books-and-the-epub-reader.md)) does not read either setting; the rows sit with the comic ones in Settings > Reader.
- **Orientation** is a `WindowMode` hook, `setReaderOrientation`, like `setImmersive`: a no-op by default (desktop); Android holds it while a chapter is open and hands it back (`null`) when the reader leaves. Portrait and landscape request the sensor variants, so the screen may still flip 180 degrees. The player's fullscreen and the reader both ask for an orientation; `requestedOrientation(playerFullscreen, reader)` picks the one the activity gets (the player's landscape wins), so leaving one never drops the other's request.
- **Volume keys** are read in the reader's key handler, so they work only while the reader is shown and has the focus (a settings sheet or a dialog returns them to the system). `volumeKeyTurn` maps a key to a page turn (volume down to the next screen, volume up back, swapped by "up is next"; the reading mode does not change them, a turn is always in reading order). Both edges of the key are consumed, or the system would still change the volume on the release. While the player engine is playing, the keys are not taken, so the volume of what plays can still be changed.

## Consequences
- Two more synced rows per work that overrides them; the sync and backup code needs no change (the prefs are in `WorkReaderPrefs`).
- A device with no volume keys (or one that does not send them to the app) shows a setting that does nothing.

## Alternatives
- **User-landscape and user-portrait requests**, which follow the system's auto-rotate switch: the player already locks with the sensor, and a reader that ignores a switched-off rotation is the point of the lock.
- **One setting for the keys with a second for inverting**: the same three states as tap zones ([0069](0069-image-sources-and-the-reader.md)) in one row.
