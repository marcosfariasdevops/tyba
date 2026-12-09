# 0148: Audiobooks

Status: accepted, 2026-12-09. Issue #537. Builds on [0124](0124-books-and-the-epub-reader.md) and the parts of API 1.14.0. Adds API 1.35.0 to [0002](0002-extension-format.md). Makes an exception to [0096](0096-chapter-transition-is-a-stop.md) for audiobooks.

## Context
Two official extensions wait for a way to list audiobooks: LibriVox (public-domain recordings, one MP3 per chapter) and Audiobookshelf (the user's own server, which keeps chapters and the listening position). A podcast episode or a video with parts plays, but neither reads as one long work: the place is per part, nothing shows how much of the book is left, and a server that keeps the position never hears of it.

## Decision

### The audiobook model
- `ContentType.AUDIOBOOK` (`"audiobook"`) is a book read aloud. Its chapters are `Detail.parts`, in order, one stream each (`streams(part.id)`), and `Part.durationSeconds` is each chapter's length. A series of audiobooks uses the series model unchanged; its terms default to volume and chapter, as for books.
- `Item.narrators` and `Detail.narrators` (lists of names) say who reads it. The player shows "Read by ..." under the author; `Detail.narrators` wins, else the item's.
- An audiobook plays in the player like a podcast: time-based history, square art, audio that goes on with the desktop window hidden. It has no download yet (a download takes the item's own stream, which a book of chapters has none of) and no archive rules. It is not pushed to AniList or MyAnimeList. Its tracking statuses read Listening, and it shares the books' score scale.

### One continuous work
- At the end of a chapter the player goes straight on to the next one, as parts already do. This is the exception to [0096](0096-chapter-transition-is-a-stop.md), which makes the end of a comic chapter a stop: an audiobook is listened to without looking at it.
- The panel's tab is called Chapters. Above the list a bar shows the place in the whole book (the sum of the chapters' lengths) and the time left; it is left out when a chapter has no length.
- Each chapter can be marked heard or not heard (`part_progress.finished`). A heard chapter is skipped when the book resumes.
- The book resumes at its last chapter and position (the history row names the chapter, `part_progress` holds its position), as parts do. Speed, the sleep timer (its end-of-item choice reads "End of current chapter"), and skipping to the previous or next chapter are the player's own.
- No schema change: `history` and `part_progress` hold everything, and both are already in backups and sync.

### API 1.35.0 (additive)
- `ContentType.AUDIOBOOK`, `Item.narrators`, `Detail.narrators`.
- Optional capability `progress`, with two calls:
  - `progress(itemId)` returns `ListeningProgress` (`partId`, `positionSeconds`, `updatedAtMillis`, `finishedPartIds`) or null;
  - `setProgress(itemId, partId, positionSeconds, finished)` returns nothing.
- **Pull.** When an audiobook opens without a chapter picked, the host asks `progress`. When the source's place changed, its chapter and position become the local place and its finished chapters are marked heard; otherwise the local place stands. The call waits at most 5 seconds.
- **Two clocks.** `updatedAtMillis` is the source's own write time of that progress, on the source's clock, and changes whenever the progress does. The device's clock may differ, so the two are compared only the first time a device reads a book's place: the source's wins when it is later than the local history row. After that the device keeps the last `updatedAtMillis` it read (a device setting per book), and the source's place counts as changed when its time differs from that one, whichever clock runs ahead. A place that matches the device's own last `setProgress` (same chapter, within a second) is the echo of that push and changes nothing.
- **Push.** The host calls `setProgress` when it saves the place: at most once a minute while playing, and always on a pause, a stop, a chapter's end and a chapter marked heard or not heard.
- A failure of either call is logged and never stops or delays playback beyond the pull's wait.
- **Compat rule.** A manifest that names `audiobook` in `types` or in a source's `types`, or declares `progress`, needs `minApi` 1.35.0, or it is refused. The host calls `progress` and `setProgress` only on a source that declares the capability on a 1.35.0 manifest and exports both functions. A host on 1.34.0 or older refuses a 1.35.0 extension with "update the app", as for every minor. Narrators need no gate: an older host ignores them.
- The extension harness records and replays `progress` and `setProgress`.

## Alternatives
- **Audiobooks as podcasts with chapters (one stream, `Detail.chapters`).** LibriVox serves one file per chapter, so the book would be a playlist of episodes, which is what this ADR avoids.
- **Entries of a series per chapter.** It reuses the series walk, but a book becomes a section of a series, resume is per entry and the time left is not known without loading every entry.
- **A progress table of its own.** `history` and `part_progress` already hold a chapter and a position per item, sync and back up.
- **Remote progress only, or local only.** The newer one wins, so listening on a device without the server, or on the server's own app, both carry over.

## Consequences
- Every `when` over `ContentType` handles `AUDIOBOOK`. Every device in a sync group needs a version that knows the type, as for books.
- An audiobook's first chapter can wait up to 5 seconds for a slow server.
- On a device's first read of a book's place a skewed source clock can still decide which place wins; after that only a change at the source does.
- Two devices that listen while the source is unreachable both keep their own place; the first to reach the source again sets it, and the other adopts it on its next open.
- Downloading an audiobook for offline listening is not possible yet.
