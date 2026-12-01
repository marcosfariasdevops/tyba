# 0137: The description's arrow ends the channel row on the video page

Status: accepted, 2026-11-30. Amends the Description point of [0129](0129-video-page-description-under-the-title.md). Issue #484.

## Context
[0129](0129-video-page-description-under-the-title.md) put the arrow that shows the description at the right of the title. A long title wraps beside it, so the title's width changes with the arrow, and the arrow sits away from the facts (views, date, category) it opens up on. Video apps put the "more" control on the line with the channel and the facts.

## Decision
- The Show or Hide description icon button (with its tooltip and its state) is the trailing content of the channel row, at its right end. The title spans the full width.
- The description opens under the channel row, before the actions.
- An item without a channel keeps the row: the facts, or nothing, then the arrow at the right end.
- Everything else in 0129's Description point stands: when the description opens by itself, and that the user's pick holds for the item.

## Alternatives
- **Keep it beside the title.** The reason for the move: the title loses width and the arrow is far from the facts.
- **Open the description under the actions.** Separates the arrow from what it opens by the action row.

## Consequences
- The channel row holds two targets: the row opens the channel, the arrow toggles the description.
