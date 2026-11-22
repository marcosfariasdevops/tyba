# Navigation

Owner decision, 2026-11-17. Before it the app had five tabs (Feed, Library, History, Browse, More); Downloads and Groups sat behind "More" and the Queue could only be seen inside the player. Revised 2026-11-19 ([#9](https://gitlab.com/marcosFariasDev/tyba/-/work_items/9), fork A): Subscriptions left the destinations and became a sub-screen of Feed, because a destination should be something opened every session.

## Destinations

The same three on every size: a bottom bar under 600dp of window width, a rail from there up, and on the desktop build from 1100dp a header instead of the rail (picked from the `prototype/desktop-shell` tag, variant B). On Android a portrait window keeps the bottom bar at any width (a tablet held upright). Settings > Appearance > Layout > Interface overrides this per device: Desktop always shows the header (on Android too), Tablet always the rail, Mobile always the bottom bar; an explicit choice wins over the window size, which only Auto follows.

1. **Feed**: the merged feed. A Subscriptions action in its top bar (`Icons.Default.Subscriptions`, before the layout action, on every layout) opens **Subscriptions**, as does the empty feed's "Open subscriptions". Subscriptions is a child of Feed (route `feed/subscriptions`): Feed stays selected in the nav, Back returns to the feed, and selecting Feed from it goes back to the feed. It keeps the channels grid with group and category chips, the layout menu, Add and "Manage groups" in its top bar. The groups list and the group editor are routes under it, so Back goes editor, groups, subscriptions, feed, and the editor asks before dropping unsaved edits. The channel page, the subscribe dialog and failed subscriptions in Settings stay as they were.
2. **Library**: Queue, History, Playlists and Downloads behind one segmented control. Playlists lists Liked, Disliked and Watch later first, then the user's. It reopens on the last section (`device.library.section`). The nav item carries a badge with the number of running or queued downloads.
3. **Browse**: one query searches every installed searchable extension at once; the results are merged, each card carries a source badge and its source's icon (letter avatar when the extension has none), and source chips (default All) filter them. Above the grid, channel chips list the creators in the results plus the subscriptions whose name matches the query; a chip opens the channel page. Opening a channel, playlist or video from the results and going back returns to the same query, results and scroll position.

Selecting the destination that is already showing scrolls its list to the top; from one of its sub-screens it goes back to its root.

## Settings

Not a destination: a gear in the top bar of the three top-level screens on a phone, the last item of the rail elsewhere, centred vertically with the destinations as one group. Categories: Playback, Third-party integrations, Downloads, Extensions (repos, install; tapping an installed extension opens its page with its instances), Data & backup. From 600dp of window width (a big phone unfolded or held sideways) it is two-pane: the categories on the left, each with its icon and a hint of what it holds (one line, two from 840dp, where the list widens), and the picked category's page on the right in a rounded pane ([#67](https://gitlab.com/marcosFariasDev/tyba/-/work_items/67)). Below 600dp it drills down. Content is capped at 720dp.

## Lists

History, Downloads and Browse results share the Feed's grid and layout menu (`MediaGrid`, `LayoutAction`), each with its own `device.*.density` setting. The Queue is always a list, because it is reordered. A list row is capped at 960dp.

## Chip rows

Filter chip rows (Feed, Subscriptions, the Browse section bar) never scroll sideways, on touch or pointer: they show as many chips as fit on one line, then a "+N" chip whose popup holds the rest under segment headers. Categories collapse first, then groups, then (only on the narrowest windows) content types; "All", the Browse source chip and every picked chip stay inline. Form chip rows (the group editor) wrap instead. The Browse channel strip stays a scrolling strip of avatars. ([#7](https://gitlab.com/marcosFariasDev/tyba/-/work_items/7))

## Channel page

Opened from any creator name, a subscription card, a Browse channel chip or the player. Banner, avatar, subscriber count, description, Subscribe/Unsubscribe (opens the subscribe dialog: groups multi-select, inline new group; the same dialog from every entry point, including the Browse result menu), then a tab row. Only the tabs the source reports show, Videos first; one tab means no row. Sources without a creator page show the channel's feed items instead.

Playlists opens a source playlist page. Community posts are read-only (text, images, counts, embedded video, poll results; no voting or comments); a card opens the post in the browser. Members-only items get an outline and a lock everywhere (cards, posts, lists), and the player says the video is for members. The page opens from cache, then refreshes in place.

## Screen search

Feed, History, Settings and Browse (outside the desktop header) search the same way: a pill field in the screen's bar, before its actions, where the screen is at least 600dp wide; below that a search action that turns the bar into the field, focused with the keyboard open, and back or the arrow ends the search. Feed's search filters the feed in place; its field and its no-match state offer the same query to Browse search across the sources.

## Desktop header

From 1100dp of window width the desktop build shows one header: wordmark, the three destinations as a connected button group, a search field and Settings. The header's field is Browse's search: it runs its query across every searchable extension, and Browse hides its own field. The field keeps the query that Browse is showing; Escape clears it and Ctrl+K focuses it. The player floats as a card in the bottom-right corner instead of the mini-player strip. Under Auto, narrower desktop windows fall back to the rail.

The desktop window is undecorated: the header is its title bar (below 1100dp, and over the expanded player, a slim title bar with the wordmark takes its place). Drag it to move the window, double-click it to maximize or restore; minimize, maximize/restore and close sit at its right end. The app draws its own resize edges and corners while the window is floating (none where the mpv video touches an edge: that canvas takes every pointer event). Leaving fullscreen restores the earlier placement. `TYBA_DECORATED=1` keeps the system frame.

## Desktop shortcuts

App-wide, on the desktop only; the Ctrl ones also work while a text field has focus, the plain ones do not.

| Keys | Action |
| --- | --- |
| Ctrl+Q | Quit for real (releases the player, like the tray's Quit) |
| Ctrl+W | Close the window, as the close button does (to the tray when "Minimize when closed" is on) |
| Ctrl+, | Settings |
| Ctrl+1 / 2 / 3 | Feed / Library / Browse |
| Ctrl+K | Focus the search field |
| Ctrl+L | Lock now (when the app lock is on) |
| Ctrl+R, F5 | Refresh the feed |
| Ctrl+Shift+P | Toggle picture-in-picture (only with something playing) |
| Ctrl+Shift+M | Toggle the mini-player: collapse the player, or expand the one playing |
| ?, Ctrl+/ | List every app and player shortcut |

These are the defaults. Settings › Keyboard shortcuts (#87, desktop only) changes the keys of every action except Ctrl+K, Ctrl+L, Esc and 0-9: the changes are a `Keymap` of overrides over the defaults (`core/.../player/Keymap.kt`, the `shortcuts.bindings` pref, backed up and synced), so a shortcut added later still reaches whoever did not change it. The player's own keys are `core/.../player/Shortcuts.kt`. The mapping from key to action is `appShortcutFor` and `shortcutFor`, which take the keymap; tested in `AppShortcutsTest`, `ShortcutsTest` and `KeymapTest`. An app action needs Ctrl or Alt (or a function key, or "?"); a player action may take a bare key. Every shortcut stands down while a key is being recorded (`KeyRecording`). "?" is ignored while a field or the expanded player has focus (Ctrl+/ always works), and Ctrl+Q, Ctrl+W, Ctrl+R, F5 and Ctrl+Shift+P are handled by the window in `:desktop`.
