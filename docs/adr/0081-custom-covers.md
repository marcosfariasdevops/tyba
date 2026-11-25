# 0081: A work's cover can be viewed large and replaced by an image of the user's own, kept on the device

Status: accepted, 2026-11-25. Issue #161.

## Context

The series page showed the source's poster as a small thumbnail with no way to see it whole, and sources often have poor, cropped or missing posters.

## Decision

- **Tap the poster to view it.** It opens over the whole window on black, fit under a bar with Close, the work's title, Change cover and, for an image of the user's own, Reset cover. Back and Esc close it. It has no zoom: a cover fits the window, and zoomimage must run on the Swing event thread, which screenshots do not.
- **Change cover** (in the viewer and the page's overflow menu) picks an image file. PNG, JPEG, WebP or GIF by its first bytes, up to 10 MB, is stored in table `custom_covers` (database 33) by source and work id, and shows instead of the source's poster on the series page and the library's tracked works. A refresh of the series never touches it.
- **Device only.** The table is left out of backups (they stay small text files) and of sync (the change log carries rows, not images); the work falls back to the source's poster elsewhere.

## Consequences

- A restore or a second device shows the source's poster until the cover is chosen again there.
- Lists that show a work's poster read its custom cover row by row.
