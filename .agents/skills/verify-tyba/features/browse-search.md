# Browse and search

Browse opens on a content type (Videos, Live, Comics) with its sources as tiles and the user's pinned sections as shelves. A search asks only the place the user is in (the type's sources, or the open source) and shows matching channels and a list grouped by source. Each result has a menu for queueing, subscribing, liking and downloading.

## Sub-features

- `browse-search`: a query typed in Browse returns the channels and items that match it.
- `browse-header-search`: on desktop, the header field ("Search your sources", Ctrl K) submits into Browse.
- `browse-result-menu`: a result's `More` menu offers Play next, Queue, Later, Save, Subscribe, Hide this channel, Like, Dislike, Mark as watched, Download, Download audio only and Open in browser.
- `browse-type`: the type bar offers only the types the sources have; a type's home lists its sources as tiles and its pinned sections as shelves (docs/library.md).
- `browse-source-page`: a source tile or a shelf's source link opens the source's page: pinned sections as shelves, the rest as chips that open the section's page, where it can be pinned.
- `browse-manage-shelves`: the Edit action opens Manage shelves (a sheet on a phone, a dialog from medium width) to pin, unpin and reorder.
- `browse-search-scope`: the field says "Search comics" or "Search Fake Channel"; results group by source with "See all N", and "Search everywhere" widens the search.

## How to get to it (user POV)

- Choose `Browse`, pick a type, then a source tile or a shelf; or type a query and press Enter.
- On desktop, type in the header field "Search your sources" and press Enter.
- In a result card, choose the `More` (⋮) button.

## Driving it with journey.sh

Preconditions:

- `seed showcase` (installs the fake-channel extension, which answers `cats`).

- **Search.** Open Browse and search. Commands: `click Browse`, `submit cats`, `expect-card cats 1`, `shot results`. Shows the "Channels" row with "Shorts Only" and cards "cats 1" to "cats 4", including `[live]` and `[videos]` variants.
- **Media-link fixture data.** Commands: `click Browse`, `submit Fixture Comic`. Shows three cards titled "Fixture Comic": the comic (fake-channel `cm1`, chapters 1, 2, 3, 10, 10.5, 11), the video series (fake-channel `sr2`, Season 1 Episodes 1-3, Season 2 Episodes 1-2, type video) and the mirror comic (fake-sources source "Fake Comics", series `fs-cm1`, chapters 1, 3, 4, 10, 10.5, 12 in "Arc 1" 1 and 3, "Arc 2" 4 and 10, "Arc 3" 10.5 and 12, so chapters 2 and 11 exist only in `cm1` and 4 and 12 only in the mirror). `submit clips` shows the clips channel "Fake Channel Clips" (`fc-clips`) with "Clip 1" to "Clip 4"; the same clips are in Fake Channel's "Clips" section, and `sr2` is in its "Shows" section. Other queries (`cats`) do not touch the comics source.
- **Result menu.** Commands: `desc More`, `shot more-menu`. The menu headed "cats 1 / Shorts Only" lists "Subscribe to Shorts Only".
- **Open a result.** `card cats 1` opens the player (see player.md).
- **Proof.** `journeys/browse-subscribe.journey` covers search and menu, and goes on to subscribe.

## Gotchas

- "Fake Live: signature check failed" and "Fake Tube: signature check failed" always show above the results. The showcase installs those two with dummy signatures, so the lines are seed noise, not a regression.
- `desc More` clicks the **first** `More` on screen, which is the first card in tree order ("cats 1").
- `browse-header-search` is not in a starter journey yet. On desktop the header field is the first text field and `type` targets the last, so it needs a new journey command before a journey can prove it.
- Searches run the real extension JS offline against fixture data. A query the fixture doesn't know returns nothing.
