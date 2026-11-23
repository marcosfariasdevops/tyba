# 0020: The expanded player's video fills its column, above one scrolling page

Status: accepted, 2026-11-20; the video-band and comments points are superseded by [0057](0057-player-page-in-the-feed-frame.md); the title-bar point is superseded by [0021](0021-player-title-bar-over-panel.md). Supersedes the "Comments tab" point of [0018](0018-comments.md).

## Context
The expanded player capped a 16:9 video at 70% of the height and put the side panel beside it from 1200dp. On a wide, short window that left app-coloured strips beside the video, and the comments sat in a panel tab where they shared a few hundred dp with Up next. A prototype compared four layouts (`proto/player-layout`). The edge-to-edge one won. The tester asked to keep the side panel beside the video and to put the comments under the description. They also said the window buttons must not move onto the video: they look like player controls, and clicking the X would seem to close the player.

## Decision
- From 1200dp the side panel (Chat, Parts, Chapters, Up next, Queue) stays a full-height column on the right, 30% of the width (360 to 640dp). The rest is one scrolling column: the video, then the details, then the comments.
- The video band spans its column's width, letterboxed in black, up to 85% of the height. In theater mode, with the panel closed, or on a narrower window, it spans the whole window (all of the height in theater). When open, the panel then sits between the details and the comments, so endless comments never push it out of reach.
- The tyba title bar stays above the player with the window buttons.
- Comments are no longer a panel tab. The first page loads when the page's end comes within 600dp of view, the next pages the same way. Replies load when the user expands a comment, as before.

## Alternatives
- **Window buttons in the player's top bar** (more height for the video). Rejected because they read as player controls.
- **Video beside a fixed details column.** Shows more at once, but makes the video small on a 16:10 or 4:3 window.
- **Side panel below the video, beside the comments.** Gives the video the full width, but the tester wanted Up next in view while watching.

## Out of scope
The music player and fullscreen layouts, which don't change.
