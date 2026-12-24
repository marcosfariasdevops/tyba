# Browse and search

Browse opens on a content type (Videos, Live, Comics) with a card per source and the user's pinned sections as shelves. A search asks only the place the user is in (the type's sources, or the open source) and shows matching channels and a list grouped by source. Each result has a menu for queueing, subscribing, liking and downloading.

## Sub-features

- `browse-search`: a query typed in Browse returns the channels and items that match it.
- `browse-header-search`: on desktop, the header field ("Search your sources", Ctrl K) submits into Browse.
- `browse-result-menu`: a result's `More` menu offers Play next, Add to queue and Save to Watch later; Download (Video or Audio only), Mark as watched, Save to playlist… and Rate (Like or Dislike); View thumbnail, Go to channel, Hide this channel and Open in browser; and Follow, the list's own action, first.
- `browse-type`: the type bar offers only the types the sources have; a type's home has a card per source and its pinned sections as shelves (docs/library.md). On a phone the types that do not fit are in the `More media types` chip.
- `browse-source-page`: a source card or a shelf's source link opens the source's page: pinned sections as shelves, the rest as chips that open the section's page, where it can be pinned.
- `browse-manage-shelves`: Manage shelves (a button from medium width, an entry of More options on a phone) opens a sheet on a phone and a dialog from medium width to pin, unpin and reorder.
- `browse-search-scope`: the field says "Search comics in 2 sources" ("Search comics" on a phone) or "Search Fake Channel"; results group by source with "See all N", and "Search everywhere" widens the search.

## How to get to it (user POV)

- Choose `Browse`, pick a type, then a source card or a shelf; or type a query and press Enter.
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
- `desc More` clicks the **first** `More` on screen, which is the first card in tree order ("cats 1").
- `browse-header-search` is not in a starter journey yet. On desktop the header field is the first text field and `type` targets the last, so it needs a new journey command before a journey can prove it.
- Searches run the real extension JS offline against fixture data. A query the fixture doesn't know returns nothing.
