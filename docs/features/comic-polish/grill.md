# Grill: comic and desktop polish (#205)

Q1 Item menu (right click and overflow) on a comic item (chapter or series): which actions? **Reading actions**: open, mark read / unread, download, save to playlist, share / copy link, go to series. No Add to queue / Play next, no Like / Dislike, no audio-only download. Video and music items keep today's menu.

Q2 History: how do comics look? **Portrait cover** (2:3, like the Library) in the same list/grid; videos stay 16:9.

Q3 Subscriptions "filter for linked media": **a chip in the filter bar that shows only media links** (linked channel groups), hiding standalone subscriptions.

Q4 Desktop pull to refresh: **the mouse wheel never triggers it**; a touch drag still does; refresh by key/button stays.

## Assumptions
- Comic loading placeholders (skeletons) everywhere a comic list/grid loads (Browse results, source pages, series, history, library) use the portrait 2:3 shape, so nothing changes shape when the cover arrives.
- The selected-volume outline on the series volume shelf must be centred on the cover (same inset on every side); today it is wider on the right.
- Right click (desktop) / long press (touch) on a volume tile opens a menu with "View cover", which opens the existing cover viewer (CoverViewer.kt) on that volume's cover.
- Language button: the series page picker (#194, ADR 0089) already exists; it is hidden because the MangaDex extension that reports Series.languages is not merged in tyba-extensions yet. No host change in this batch.
- New strings in English with pt and zh translations.
- feat/202-deepening-6 (another session) refactors ui actions onto an action runner; keep changes local to avoid conflicts.
