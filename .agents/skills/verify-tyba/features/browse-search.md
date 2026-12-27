# Browse and search

Browse opens on all sources: a content type (Videos, Live, Comics) with the user's pinned sections as shelves, beside the list of sources from an expanded window. A search asks only the place the user is in (the type's sources, or the open source) and shows matching channels and a list grouped by source. Each result has a menu for queueing, subscribing, liking and downloading.

## Sub-features

- `browse-search`: a query typed in Browse returns the channels and items that match it.
- `browse-header-search`: on desktop, the header field ("Search your sources", Ctrl K) submits into Browse.
- `browse-result-menu`: a result's `More` menu offers Play next, Add to queue and Save to Watch later; Download (Video or Audio only), Mark as watched, Save to playlist… and Rate (Like or Dislike); View thumbnail, Go to channel, Hide this channel and Open in browser; and Follow, the list's own action, first.
- `browse-type`: the type bar offers only the types the sources have; a type's home has its pinned sections as shelves (docs/library.md). Below an expanded window a chip (tag `browse-type-chip`) picks the type from a menu.
- `browse-sources`: the list of sources (tag `browse-sources`; a row is `browse-source-<key>`) is a pane from an expanded window and a sheet behind the `browse-sources-chip` chip below it: All sources with their number, the pinned ones, then the rest by name.
- `browse-source-page`: a row of the list or a shelf's source link opens the source's page: a pin in the bar and its sections as chips, one shown at a time as a grid. `See all` on a shelf opens the section's page, where the shelf can be pinned.
- `browse-go-to-source`: typing the start of a source's name offers it under "Go to source", and Enter opens it; "Search “…” in" searches the text in all sources or one of them.
- `browse-manage-shelves`: Manage shelves (an entry of More options) opens a sheet on a phone and a dialog from medium width to pin, unpin and reorder.
- `browse-search-scope`: the field says "Search comics or go to a source" ("Search or go to a source" on a phone) or "Search in Fake Channel"; results group by source with "See all N", and "Search everywhere" widens the search.

## How to get to it (user POV)

- Choose `Browse`, pick a type, then a source of the list or a shelf; or type a query and press Enter.
- On desktop, type in the header field "Search your sources" and press Enter.
- In a result card, choose the `More` (⋮) button.

## Driving it with journey.sh

Preconditions:

- `seed showcase` (installs the fake-channel extension, which answers `cats`).

- **Search.** Open Browse and search. Commands: `click Browse`, `submit cats`, `expect-card cats 1`, `shot results`. Shows the "Channels" row with "Shorts Only" and cards "cats 1" to "cats 4", including `[live]` and `[videos]` variants.
- **Media-link fixture data.** `submit Fixture Comic`, then `click Search everywhere` (Browse opens on Videos, which leaves the comics source out), finds three works with that title and `submit clips` the channel "Fake Channel Clips"; the fixtures are described in [media-links.md](media-links.md). Other queries (`cats`) do not touch the comics source.
- **Result menu.** Commands: `desc More`, `shot more-menu`. The menu headed "cats 1 / Shorts Only" lists "Follow Shorts Only".
- **Open a result.** `card cats 1` opens the player (see player.md).
- **Proof.** `journeys/browse-subscribe.journey` covers search and menu, and goes on to subscribe.

## Gotchas

- "Fake Live: signature check failed" and "Fake Tube: signature check failed" always show above the results. The showcase installs those two with dummy signatures, so the lines are seed noise, not a regression.
- `submit` with text that starts a source's name (`Fake`) opens that source, as Enter does; pick `All sources` under "Search “…” in" to search it.
- `desc More` clicks the **first** `More` on screen, which is the first card in tree order ("cats 1").
- `browse-header-search` is not in a starter journey yet. On desktop the header field is the first text field and `type` targets the last, so it needs a new journey command before a journey can prove it.
- Searches run the real extension JS offline against fixture data. A query the fixture doesn't know returns nothing.
