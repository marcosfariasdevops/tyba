# Grill: audit-fixes (#198)

The findings come from a whole-repo audit; each has a concrete scenario in issue #198. The user asked to fix all of them.

## Answers

- Q: PR #197 (backup/restore refactor) touches the backup files. A: merge every pending PR first (done: #197 merged into dev), so the batch starts from dev with the new restore code.
- Q: Android backup (finding 7): A: `android:allowBackup="false"`; the app's own backup covers the data.

## Assumptions (planner applies them)

- Every fix comes with one test that fails before it, where the logic is testable in `core` (JVM). Platform-only fixes (Android manifest, PlaybackService, mpv release) need no unit test if none is practical; say so in the plan.
- Finding 1: a stored rule that is not a valid regex matches nothing (same as `GroupRule` in Groups.kt). Restore and sync keep the rule as is; no validation error at restore.
- Finding 2: on a failed batch write, rows of subscriptions that no longer exist are dropped and the rest written; buffers are emptied after every attempt so one failure never repeats.
- Finding 3: Replace never matches links by name. Merge matches a local link only when the name is equal (ignoring case) AND the member sets overlap.
- Finding 4: like `tracked`: a backup volume wins only if there is no local one or it is newer by `updatedAtMillis`.
- Finding 5: allowed subtitle/stream URLs: http(s), and local paths only under the app's managed download location (downloaded files). Anything else from an extension is dropped (subtitle) or fails (stream) with a clear error. ffmpeg/ffprobe get `-protocol_whitelist` covering http, https, tls, tcp, crypto, and file only where the app itself passes a local file.
- Finding 6: only trusted controllers (`isTrusted`) or this app's package get the session; system UI (notification, Bluetooth, Android Auto) counts as trusted per Media3.
- Finding 8: export streams JSON into gzip with no cap; decode keeps a cap as a zip-bomb guard, raised to 512 MB. Auto-backup that fails says so in the existing error log/report path and does not retry more than once per interval.
- Finding 9: count finished entries for all works at once in the Mihon import (one grouped query); no schema migration in this batch.
- Finding 11: `-rw_timeout 30000000`; CR and LF stripped from header names and values.
- Finding 12: 2 MB cap for chapters JSON and transcripts, using `getCapped`.
- Finding 13: bad NewPipe entries are skipped and counted like other skipped ones; zip entry copy capped at 256 MB, then `BackupRejected`.
- Finding 14: `release()` stops the poll loop and clears `source` before closing the port.
- Finding 15: compare the entry number as a Double with the count.
- Finding 16: when Content-Length is known and fewer bytes arrived, the download fails (retryable) and the part file stays.
- Finding 17: a job is registered under the same lock as `claim()`, or `process()` returns at once when the row is no longer RUNNING.
- Finding 18: YouTube host is `youtube.com` or a subdomain of it.
- Finding 19: auto-backup file names use UTC; existing local-time names still prune correctly by the time they encode.
- Finding 20: a NaN or infinite score counts as no score.
- No ADR is needed: every fix keeps documented behaviour (ADR 0003, 0085, 0086, 0087). If a plan finds one that changes documented behaviour, it adds a short ADR.
