# 0073: The player's back arrow sits in the video's bar; Description and Comments show from the start

Status: accepted, 2026-11-23. Supersedes the Frame and Back points of [0058](0058-player-page-in-the-feed-frame.md); amended 2026-11-29 (issue #399); the Details point is superseded by [0129](0129-video-page-description-under-the-title.md); the Back point's bar chrome was amended by [0159](0159-floating-player-hud-and-fullscreen-drawer.md) and restored/updated by [0160](0160-material3-expressive-player-controls.md).

## Context
ADR 0058 kept a column as wide as the rail on the player page, holding only the back arrow. The tester found it wasted width: the rail disappears when the player opens, yet its space stayed. The Description | Comments group also showed each button only once its content had loaded, so the buttons popped in one after the other.

## Decision
- **Frame:** the page sits on the chrome under the window buttons, with no rail column. The panes take the whole width, inset as the content card is.
- **Back:** the back arrow sits on the video's top bar, before the title, and hides with the controls. In fullscreen it is the collapse arrow.
- **Details:** Description and Comments show as soon as the page opens. Each card shows a loading indicator until its content arrives; a video with no description says so. Comments disappear only once the source is known not to offer them.
- **Compact height:** on a window under 480dp tall (a phone in landscape) the page drops the pane margins, the rounded cards and the inner padding; the video spans the window width and the details sit below it, inside the system bar and cutout insets. Taller windows keep the frame.

## Alternatives
- **Keep the column, narrower.** Still a strip holding one button.
- **Back arrow on its own row above the panes.** Costs a row of video height.

## Consequences
- The video and details are wider by the rail's width.
- The page's back arrow is out of sight while the controls are hidden; Escape and the system back still collapse the player.
