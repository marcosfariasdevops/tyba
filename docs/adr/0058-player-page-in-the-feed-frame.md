# 0058: The player page keeps the Feed's frame

Status: accepted, 2026-11-23; the Frame and Back points are superseded by [0073](0073-player-back-in-the-video-bar.md), the Description | Comments group by [0123](0123-video-page-description-under-the-title.md). Supersedes [0021](0021-player-title-bar-over-panel.md), the video-band and comments points of [0020](0020-full-width-player-page.md) and the Save point of [0056](0056-player-bar-and-details.md). Continues [0045](0045-feed-view-button-and-rail-card.md) and [0048](0048-browse-search-and-player-supporting-pane.md). Issue #130.

## Context
Opening a video swapped the Feed's frame (rail, rounded content card, window buttons on the chrome) for a different page: a full-bleed video band, the window title bar over the side panel only, and a collapse arrow on the video. The jump read as leaving the app. Under the title, Save hid Watch later in a menu. A prototype (`proto/128-player-tab`) compared three layouts; the tester picked the one with rounded panes and button groups, then asked for the Feed's proportions.

## Decision
- **Frame:** the page sits on the chrome colour. Above it only the window buttons, as in the rail layout (no wordmark). With a rail, the left column is as wide as the rail was and holds only the back arrow at its top. The panes take the content card's place and edges. Without a rail the back arrow has its own row above the panes.
- **Panes:** Material's supporting-pane scaffold as before (ADR 0048). The main pane is a rounded card: the video with rounded corners, up to 85% of the pane's height, then the details. The side panel beside it is a rounded card too; on one pane it stays the levitated sheet.
- **Menus:** connected button groups, read as a tab list (one tab selected). Under the details, Description | Comments over one card (views, date and category move under the channel's name). In the side panel, its tabs; a tab the item has nothing in is left out, not greyed, because Material keeps a connected group to a few choices (amended 2026-11-23, issue #146).
- **Back:** the page's back arrow collapses the player; the video's bar has the collapse arrow only in fullscreen.
- **Actions:** Like | Dislike, Watch later (a toggle), Save (bookmark icon; opens the playlist picker), Download as a split button whose arrow offers audio only, then ⋮.

## Alternatives
- **Tab rows under the video and in the panel** (prototype A). Plain, but a second visual language next to the Feed's chips and button groups.
- **One long page with stacked side sections** (prototype B). No switching, but the comments push Up next out of reach.
- **The app's top bar over the player.** Repeated the video's own buttons and cost height.

## Consequences
- The window buttons no longer slide over the video at the top edge; theater keeps the frame.
- On a wide window the video is narrower than the old full-bleed band, by the rail's width.
