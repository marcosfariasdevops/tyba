# 0056: The player bar keeps the essentials; one options menu holds the rest

Status: accepted, 2026-11-23; the Save point is superseded by [0058](0058-player-page-in-the-feed-frame.md); the Bar and Options points were superseded by [0159](0159-floating-player-hud-and-fullscreen-drawer.md) and [0160](0160-material3-expressive-player-controls.md). Continues [0046](0046-material3-adaptive-feed-first.md) and [0050](0050-material-overlays.md). Issue #128.

## Context
The control bar could carry about 15 buttons on a wide window: captions, comments mode, audio language, speed, quality, a settings menu, theater, bookmark, panel, PiP and fullscreen beside the transport. Its settings menu opened further dropdowns. Under the title, five tonal buttons scrolled sideways on a phone, and the item menu's other actions (play next, queue, mark watched, open in browser, hide channel) were missing. A stats card repeated the like and chapter counts. A prototype (`proto/128-player-m3`) was tried, and the tester picked it.

## Decision
- **Bar:** transport, volume and time, the current chapter (which opens Chapters), then captions, options, panel, PiP and fullscreen. Under 560dp, captions and options sit beside the title, as before.
- **Options:** one surface. It is a `DropdownMenu` with a pointer and from 560dp, and a `ModalBottomSheet` on touch and on a compact bar. Quality, Speed, Audio language, Comments and Sleep timer show their value and drill into a list of choices in the same surface. Audio only, Skip silence, Normalize volume, Loop and Theater are switches that keep it open. Add bookmark, Screenshot and Stats run and close it.
- **Actions:** connected Like | Dislike toggle buttons with their counts, Save (a menu: Watch later and Save to playlist…), Download (icon only under 480dp), and a trailing ⋮ with the same item menu as everywhere else.
- **About:** the channel is a list item. Views, date and category head the description card, and the whole card expands it. The stats card leaves the video page. The music player keeps its own layout.

## Alternatives
- **Keep speed and quality on a wide bar.** One tap less, but a bar that changes with the width, and nine buttons competing with the transport.
- **Nested dropdowns.** What the settings menu did. They are hard to reach on touch and don't follow Material's menu guidance.

## Consequences
- Theater moves into Options (the `t` shortcut still toggles it).
- The side panel is unchanged here. Its layout gets its own decision.
