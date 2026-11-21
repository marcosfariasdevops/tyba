# 0022: Distractions are hidden by app-wide switches

Status: accepted, 2026-11-20. Extends [0002](0002-extension-format.md) and [0018](0018-comments.md).

## Context
Users want to turn off the parts of the app that pull attention away: comments, Shorts, live streams, related videos and trending feeds. Lives are known by `ContentType.LIVE`, but extensions had no way to say an item is a Short.

## Decision
- Settings → Distractions holds global switches: Comments below the video, Hide Shorts, Hide live streams, Hide Up next, Hide Explore feeds, Hide members-only content (items and posts with `membersOnly`, on every surface: feed in SQL, others on the loaded page). All show by default.
- API 1.19.0: `Item.short` marks a short-form vertical video. The host never guesses from duration or URL. Extensions that do not set it show their items as regular videos.
- The feed filters Shorts and lives in SQL (`feed_items.short`), so its page size still holds. Search, Explore, channel tabs and Up next filter the loaded page. Hiding Shorts or lives also hides the channel Shorts and Live tabs.
- The global comments switch overrides each source's own switch (ADR 0018) without changing it, so turning it back on restores each source's choice.

## Out of scope
Per-source or per-group distraction settings, hiding by keyword or channel, a schedule.
