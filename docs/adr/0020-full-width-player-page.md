# 0020: The expanded player is a full-width video above one scrolling page

Status: accepted, 2026-11-20. Supersedes the "Comments tab" point of [0018](0018-comments.md).

## Context
The expanded player capped a 16:9 video at 70% of the height and put the side panel beside it from 1200dp. On a wide, short window that left app-coloured strips beside the video, and the comments sat in a panel tab where they shared a few hundred dp with Up next. A prototype compared four layouts (`proto/player-layout`). The full-width one won. Tester feedback on it said the comments belong under the description, and the window buttons must not move onto the video: they look like player controls, and clicking the X would seem to close the player.

## Decision
- The video band spans the window's width, letterboxed in black, up to 85% of the height (all of it in theater mode). The tyba title bar stays above it with the window buttons.
- Below it, one page scrolls: the details, then the comments. From 1200dp the side panel (Chat, Parts, Chapters, Up next, Queue) sits to their right, one window tall with its own scroll. On a narrower window it sits between the details and the comments, so endless comments never push it out of reach.
- Comments are no longer a panel tab. The first page loads when the page's end comes within 600dp of view, the next pages the same way. Replies load when the user expands a comment, as before.

## Alternatives
- **Window buttons in the player's top bar** (more height for the video). Rejected because they read as player controls.
- **Video beside a fixed details column.** Shows more at once, but makes the video small on a 16:10 or 4:3 window.

## Out of scope
The music player and fullscreen layouts, which don't change.
