# Navigation

Owner decision, 2026-11-17. Before it the app had five tabs (Feed, Library, History, Browse, More); Downloads and Groups sat behind "More" and the Queue could only be seen inside the player. Revised 2026-11-19 ([#9](https://gitlab.com/marcosFariasDev/tyba/-/work_items/9), fork A): Subscriptions left the destinations and became a sub-screen of Feed, because a destination should be something opened every session.

## Destinations

The same three on every size, drawn by Material 3 Adaptive's `NavigationSuiteScaffold` ([ADR 0046](../../adr/0046-material3-adaptive-feed-first.md)). Under Auto the window's size class decides, as Material picks it: the short bottom bar on a compact window (under 600dp), the short bar with icons beside labels on a short one (a phone held sideways), the collapsed wide rail otherwise. The rail is always the collapsed one, with no button to expand it ([ADR 0057](../../adr/0057-rail-always-collapsed.md)). Settings > Appearance > Layout > Interface overrides this per device: Desktop and Tablet show the rail, Mobile the bottom bar.

1. **Feed**: the merged feed. A Subscriptions action in its top bar (`Icons.Default.Subscriptions`, before the layout action, on every layout) opens **Subscriptions**, as does the empty feed's "Open subscriptions". Subscriptions is a child of Feed (route `feed/subscriptions`): Feed stays selected in the nav, Back returns to the feed, and selecting Feed from it goes back to the feed. It keeps the channels grid with group and category chips, the layout menu, Add and "Manage groups" in its top bar. The groups screen is a route under it, laid out as list-detail ([ADR 0047](../../adr/0047-list-detail-library-settings-groups.md)): the groups beside the group editor on two panes, one after the other on one, so Back goes editor, groups, subscriptions, feed, and the editor asks before dropping unsaved edits. The channel page, the subscribe dialog and failed subscriptions in Settings stay as they were.
2. **Library**: the tracking lists (In progress, Planned, Completed, On hold, Dropped, Again, named Watching, Plan to watch and so on by type, each with its count) under a Tracking heading, then the user's tags under a Tags heading ([ADR 0084](../../adr/0084-tracked-work-tags.md)), then Updates, History, Queue, Bookmarks, Playlists and Downloads under a Library heading ([ADR 0070](../../adr/0070-tracking-lists.md)), as Material's list-detail layout ([ADR 0047](../../adr/0047-list-detail-library-settings-groups.md)): on two panes the sections sit beside the picked one; on one pane Library opens on its start section with a Back arrow to the list. Playlists lists Liked, Disliked and Watch later first, then the user's. It opens on the section set in Settings › Appearance › Library opens on (`device.library.start`); a section picked later lasts until the app closes. The nav item carries a badge with the number of running or queued downloads.
3. **Browse** ([ADR 0080](../../adr/0080-browse-by-type.md)): a bar of the content types the installed sources offer (Videos, Live, Music, Podcasts, Comics; the last one picked is remembered per device). A type's home lists its sources as tiles, then a shelf for each pinned section of that type (title, source link, See all), then "N more sections you can pin" and Manage shelves. Pins are one synced, ordered list; until edited it holds each source's first section. Manage shelves (a dialog from medium width, a bottom sheet on compact) pins, unpins and reorders every section by type. A source's page (route `browse/source`) opens its pinned sections as shelves and its other sections as chips; a section's page (route `browse/section`) is its paged grid with a pin action. Search goes where the user is: the type's sources, or the open source; results are a list grouped by source, each with "See all N", and "Search everywhere" drops the type. Each result carries its source's icon; channel chips above the results list the creators found and the subscriptions whose name matches. Opening a channel, playlist or video from Browse and going back returns to the same place, results and scroll position.

Selecting the destination that is already showing scrolls its list to the top; from one of its sub-screens it goes back to its root.

## Settings

The last item of the bar or rail, centred vertically with the destinations as one group on the rail. Categories: Playback, Third-party integrations, Downloads, Extensions (repos, install; tapping an installed extension opens its page with its instances), Data & backup. It is Material 3 Adaptive's list-detail layout ([ADR 0046](../../adr/0046-material3-adaptive-feed-first.md)), laid out by the window's size class. On one pane (compact and medium, under 840dp) the categories come first, each with its icon and a hint of what it holds; a pick opens the category's page, and Back or the bar's arrow returns to the list. On two panes (expanded and up) the list (320dp, hints on two lines) and the picked category's page, in a rounded pane, sit side by side with Material's spacer and a drag handle that resizes them; with nothing picked yet the page is the first category's, as in Android's own settings ([#67](https://gitlab.com/marcosFariasDev/tyba/-/work_items/67), #106). Margins are the window's: 16dp compact, 24dp from medium. Content is capped at 720dp.

## Lists

History, Downloads and Browse results share the Feed's grid and layout menu (`MediaGrid`, `LayoutAction`), each with its own `device.*.density` setting. The Queue is always a list, because it is reordered. A list row is capped at 960dp.

## Chip rows

Filter chip rows (Feed, Subscriptions, the Browse type bar and a source's section chips) never scroll sideways, on touch or pointer: they show as many chips as fit on one line, then a "+N" chip whose popup holds the rest under segment headers. Categories collapse first, then groups, then (only on the narrowest windows) content types; "All", the Browse source chip and every picked chip stay inline. Form chip rows (the group editor) wrap instead. The Browse channel strip stays a scrolling strip of avatars. ([#7](https://gitlab.com/marcosFariasDev/tyba/-/work_items/7))

## Channel page

Opened from any creator name, a subscription card, a Browse channel chip or the player. Banner, avatar, subscriber count, description, Subscribe/Unsubscribe (opens the subscribe dialog: groups multi-select, inline new group; the same dialog from every entry point, including the Browse result menu), then a tab row. Only the tabs the source reports show, Videos first; one tab means no row. Sources without a creator page show the channel's feed items instead.

Playlists opens a source playlist page. Community posts are read-only (text, images, counts, embedded video, poll results; no voting or comments); a card opens the post in the browser. Members-only items get an outline and a lock everywhere (cards, posts, lists), and the player says the video is for members. The page opens from cache, then refreshes in place.

## Screen search

Feed, History, Settings and Browse search the same way: a pill field in the screen's bar, before its actions, where the screen is at least 600dp wide; below that a search action that turns the bar into the field, focused with the keyboard open, and back or the arrow ends the search. Feed's search filters the feed in place; its field and its no-match state offer the same query to Browse search across the sources.

## Feed View pane

The Feed is Material's supporting-pane layout (ADR 0046). The grid is the main pane and the View options (Filter, Layout, Actions) are its supporting pane. On a two-pane window (840dp and up) the pane sits beside the feed and can be dragged wider or narrower; the View button and the pane's close button hide or show it, remembered per device. On a one-pane window the View button lifts the pane over the feed as a bottom sheet, which drags taller and closes with back, a tap on the scrim or its close button. The feed's margins follow the window class (16dp compact, 24dp from medium).

## Player panel

The expanded player is Material's supporting-pane layout too. The video with its controls, details and comments is the main pane; the side panel (Comments or Chat, Parts, Chapters, Transcript, Bookmarks, Up next, Queue) is the supporting pane, opened and closed by the panel button. On a two-pane window (840dp and up) it sits beside the video, starts open and drags between 360, 480 and 640dp; theater and fullscreen hide it. On a one-pane window the panel button lifts it as a bottom sheet under the video, without a scrim so the video stays usable; it starts closed, drags taller, and back or Esc close it before they leave the player.

## Desktop window

The desktop window is undecorated. In the rail layouts a strip of chrome above the content card holds minimize, maximize/restore and close and is the drag area; in the bottom-bar layout, and over the expanded player, a slim title bar with the wordmark takes its place. Drag it to move the window, double-click it to maximize or restore. The player floats as a card over the content from medium width. The app draws its own resize edges and corners while the window is floating (none where the mpv video touches an edge: that canvas takes every pointer event). Leaving fullscreen restores the earlier placement. `TYBA_DECORATED=1` keeps the system frame.

## Desktop shortcuts

App-wide, on the desktop only; the Ctrl ones also work while a text field has focus, the plain ones do not.

| Keys | Action |
| --- | --- |
| Ctrl+Q | Quit for real (releases the player, like the tray's Quit) |
| Ctrl+W | Close the window, as the close button does (to the tray when "Minimize when closed" is on) |
| Ctrl+, | Settings |
| Ctrl+1 / 2 / 3 | Feed / Library / Browse |
| Ctrl+K | Open Browse and focus its search field |
| Ctrl+L | Lock now (when the app lock is on) |
| Ctrl+R, F5 | Refresh the feed |
| Ctrl+Shift+P | Toggle picture-in-picture (only with something playing) |
| Ctrl+Shift+M | Toggle the mini-player: collapse the player, or expand the one playing |
| ?, Ctrl+/ | List every app and player shortcut |

These are the defaults. Settings › Keyboard shortcuts (#87, desktop only) changes the keys of every action except Ctrl+K, Ctrl+L, Esc and 0-9: the changes are a `Keymap` of overrides over the defaults (`core/.../player/Keymap.kt`, the `shortcuts.bindings` pref, backed up and synced), so a shortcut added later still reaches whoever did not change it. The player's own keys are `core/.../player/Shortcuts.kt`. The mapping from key to action is `appShortcutFor` and `shortcutFor`, which take the keymap; tested in `AppShortcutsTest`, `ShortcutsTest` and `KeymapTest`. An app action needs Ctrl or Alt (or a function key, or "?"); a player action may take a bare key. Every shortcut stands down while a key is being recorded (`KeyRecording`). "?" is ignored while a field or the expanded player has focus (Ctrl+/ always works), and Ctrl+Q, Ctrl+W, Ctrl+R, F5 and Ctrl+Shift+P are handled by the window in `:desktop`.
