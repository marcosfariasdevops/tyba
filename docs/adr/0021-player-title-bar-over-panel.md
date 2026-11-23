# 0021: The expanded player's title bar sits over the side panel

Status: accepted, 2026-11-20; superseded by [0057](0057-player-page-in-the-feed-frame.md). Supersedes the title-bar point of [0020](0020-full-width-player-page.md).

## Context
ADR 0020 kept tyba's title bar above the whole expanded player, so the video started 40dp down. The tester wanted the video to reach the top of the window, but not with the window buttons in the player's top control bar, where they read as player controls. A prototype (`proto/player-window-controls`) compared four placements. The tester picked the bar over the side panel.

## Decision
- With the side panel beside the video (from 1200dp, not in theater mode, panel open), the title bar spans only the panel column, above its tabs. The video column reaches the window's top.
- Without the side panel, no bar shows while watching. The title bar slides down over the video when the pointer touches the window's top 6dp, and hides 0.7s after the pointer leaves it.
- The music player keeps the full-width title bar above it. Fullscreen has none.

## Alternatives
- **Title bar above the whole player** (0020). Costs 40dp of video and leaves an app-coloured strip over it.
- **Bar only at the top edge, always.** Hides the window buttons even when the panel has room for them.
- **No window buttons in the expanded player.** You would have to collapse the player to minimise or close the window.
