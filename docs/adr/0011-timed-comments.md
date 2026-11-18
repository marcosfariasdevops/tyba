# 0011: Time-synced comments are drawn by the app

Status: accepted, 2026-11-18. Extends [0002](0002-extension-format.md) and [0010](0010-live-chat.md).

## Context
Bilibili's danmaku are comments tied to a moment of the video. Drawing them as subtitles would differ per engine (mpv, Media3) and per platform.

## Decision
- Time-synced comments are an app feature, drawn by the app on both platforms, not subtitles.
- API 1.14.0: capability `timed-comments`; `timedComments(id, fromSeconds)` returns the comments with `atSeconds` in `[fromSeconds, untilSeconds)` (windowed: the host asks for the next window as playback nears `untilSeconds`, and again after a seek). `id` is the played part's id when the item has parts.
- The player has a Comments control with three modes: Off, Side panel (a list that follows playback) and Over the video (scrolling, top and bottom comments). The mode is remembered per device (`player.comments`, default Side panel).
- Live chat uses the same two display modes (Side panel, Over the video) instead of its own tab.

## Out of scope
Posting comments, regular (non-time-synced) comments below the video, filtering by keyword.
