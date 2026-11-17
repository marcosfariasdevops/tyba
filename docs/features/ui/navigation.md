# Navigation

Owner decision, 2026-11-17. Before it the app had five tabs (Feed, Library, History, Browse, More); Downloads and Groups sat behind "More" and the Queue could only be seen inside the player.

## Destinations

The same four on every size: a bottom bar under 600dp of window width, a rail from there up.

1. **Feed**: the merged feed.
2. **Subscriptions**: the channels grid with group chips. "Manage groups" in the top bar opens the groups list; the group editor is its own route, so Back returns to the list and asks before dropping unsaved edits.
3. **Library**: Queue, History and Downloads behind one segmented control. It reopens on the last section (`device.library.section`). The nav item carries a badge with the number of running or queued downloads.
4. **Browse**: search in installed extensions.

Selecting the destination that is already showing scrolls its list to the top; from one of its sub-screens it goes back to its root.

## Settings

Not a destination: a gear in the top bar of the four top-level screens on a phone, an item pinned to the bottom of the rail elsewhere. Categories: Playback, Downloads, Extensions (repos, install, instances), Data & backup. From 840dp of window width it is two-pane (categories left, content right); below that it drills down. Content is capped at 720dp.

## Lists

History, Downloads and Browse results share the Feed's grid and layout menu (`MediaGrid`, `LayoutAction`), each with its own `device.*.density` setting. The Queue is always a list, because it is reordered. A list row is capped at 960dp.
