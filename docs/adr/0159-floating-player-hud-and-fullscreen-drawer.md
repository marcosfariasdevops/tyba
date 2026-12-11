# 0159: Floating player HUD capsule and fullscreen/theater side drawer

Status: superseded by [0160](0160-material3-expressive-player-controls.md), 2026-12-10. Supersedes the Bar and Options points of [0056](0056-player-bar-and-details.md) and amends the Back point's chrome of [0073](0073-player-back-in-the-video-bar.md). Issue #583.

## Context
The video player overlay used full-width top and bottom black gradient bands with a single left-aligned bottom row (`Prev`, `Play`, `Next`, `Volume`, `0:12 / 10:00`, `Chapter`, `CC`, `Settings`, `Panel`, `PiP`, `Fullscreen`) and dropdown or modal sheet menus. `tyba` already renders seek-bar frame previews, chapter breaks, SponsorBlock segments, bookmarks and comment heat, which fit a cleaner floating HUD inspired by Juxtopposed's VLC redesign (*"I Redesigned VLC After 25 Years"*). In fullscreen and theater modes, opening options or chapters also covered the center of the video or required leaving fullscreen.

## Decision
- **Floating translucent HUD:** replace the edge-to-edge top and bottom black gradient bands with floating, rounded translucent dark-glass capsules inset from the video edges. The top chrome holds a translucent pill with the Back/Collapse button and video title, plus a matching right pill when fullscreen actions or compact pickers are present. The bottom HUD capsule draws its rounded translucent background and hairline border without clipping children above its bounds, so seek-bar frame previews, comment heat curves, moment cards and hover labels still rise cleanly above the track.
- **Seek row with flanking timestamps:** flank the seek bar with the current position on the left (or the `Live` chip when live) and the total duration on the right; tapping or clicking the right timestamp toggles between total duration and `-remaining` time.
- **Balanced 3-zone bar and compact pill:** on medium and expanded bars, lay out the bottom row in three zones: left (volume control, clickable current chapter pill, and active sleep timer), centered transport controls (`Previous`, prominent circular `Play`/`Pause`, `Next`), and right (subtitles, settings, side panel/drawer toggle, PiP and fullscreen). On compact/touch widths, keep the centered Play/Prev/Next overlay over the video and render a compact floating bottom pill holding the seek row plus chapter/sleep indicator, panel toggle, PiP and fullscreen while keeping Subtitles and Settings in the top-right pill.
- **Fullscreen and theater side drawer:** in fullscreen and theater modes, instead of dropdowns or bottom sheets, open a translucent floating side drawer over the right edge of the video between the top and bottom HUD chrome, with tabs for Options (tracks, playback switches, actions), Subtitles, Chapters and Queue, so adjustments happen without leaving fullscreen or covering the center of the video.

## Alternatives
- **Keep edge-to-edge gradient bands with Material dropdowns.** Leaves the transport crowded on the left and covers the video center or exits fullscreen when inspecting chapters, tracks or queue.
- **Blur/clip the entire bottom capsule with `Surface`.** Clipping the capsule to its rounded shape cuts off `SeekBar` frame previews, moment cards and comment heat curves drawn above the track.

## Consequences
- `0056`'s Options dropdown/bottom sheet remains in use outside fullscreen and theater modes; fullscreen and theater route Options, Subtitles, Chapters and Queue into the overlay side drawer.
- `0073`'s Back/Collapse button stays in the video's top-left bar before the title and still hides with the controls, now inside a floating pill rather than a full-width gradient band.
- Player UI and state tests cover the floating capsules, `-remaining` time toggle, 3-zone layout and fullscreen/theater side drawer.
