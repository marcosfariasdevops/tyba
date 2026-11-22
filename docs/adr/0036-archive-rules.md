# 0036: Archive rules by source, type and length

Status: accepted, 2026-11-22. Extends [ADR 0004](0004-downloads-archive.md).

## Context
ADR 0004 archives every watched item, and every new item of an "always archive" creator, at the quality being watched. Users want to keep some of it out (a whole source, long videos) or keep it smaller (music as audio, a lower quality for archived video) without turning archiving off.

## Decision
- **Ordered rules, first match wins.** A rule matches on any of: **source** (an extension, or RSS), **content type** (video, music, podcast) and **length** ("longer than" 15 min, 30 min, 1 h or 2 h, picked on a slider with those stops). An unset condition matches anything. An item whose length is unknown never matches a length condition.
- **Actions:** **archive** (as ADR 0004), **never**, **audio only**, or **at most** a height (360p to 1080p). A quality cap lowers the watched quality, never raises it. With no matching rule, ADR 0004 applies unchanged.
- **Where:** both archive triggers (the 30 s rule and always-archive) go through the rules. Manual downloads ignore them.
- **Stored** as one synced setting (`downloads.archiveRules`, a JSON list), so rules follow the user across devices (ADR 0028) and backups, unlike the files themselves.
- **Editor:** Settings › Downloads › Archive lists the rules in order, with move up, move down, edit and delete, and a dialog to add or edit one.
- Live streams stay out of the archive (ADR 0004 is unchanged), and no re-encoding is done: a quality cap or audio-only gives most of the space saving at no CPU cost.

## Consequences
- A rule change applies to items archived from then on; files already archived are not removed or re-fetched.
- An item the rules skip is not added to the removed list (#71): changing a rule lets it be archived the next time it is watched.
