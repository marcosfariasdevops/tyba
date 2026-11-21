# 0025: Podcasting 2.0 chapters and transcripts come from the RSS item

Status: accepted, 2026-11-20. Extends [0012](0012-subtitle-conversion.md) for the conversion.

## Context
RSS podcasts carry `podcast:chapters` and `podcast:transcript` tags. The player already has a chapter model (seek bar, Chapters tab) and a subtitle pipeline.

## Decision
- The feed parser stores the chapters URL and the transcript URLs and types on the feed item (Room 17); nothing is fetched at refresh.
- When an item plays, the host fetches the chapters file and the transcript through the shared HTTP client (so the proxy and DoH apply), within 8 s; a failure leaves them out and playback goes on.
- Chapters map startTime, title and img to `Chapter`; `toc: false` entries are dropped, the rest stay sorted by start.
- Transcripts are ranked text/vtt, application/x-subrip, application/json, text/html; the first one that fetches and has timing wins. SRT and the JSON transcript format are converted to WebVTT in core (the JSON one is a new converter beside ADR 0012's). HTML has no timing and is skipped.
- The winner is offered as a subtitle track (language `und`) and as cues in a Transcript tab of the player side panel (current line highlighted, tap to seek, search).
- `podcast:person`, `itunes:episode` and `itunes:season` are not read.
