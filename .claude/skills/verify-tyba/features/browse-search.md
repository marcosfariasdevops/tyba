# Browse and search

Browse searches every installed source at once and shows matching channels and a results grid. Each result has a menu for queueing, subscribing, liking and downloading.

## Sub-features

- `browse-search`: a query typed in Browse returns the channels and items that match it.
- `browse-header-search`: on desktop, the header field ("Search your sources", Ctrl K) submits into Browse.
- `browse-result-menu`: a result's `More` menu offers Play next, Queue, Later, Save, Subscribe, Hide this channel, Like, Dislike, Mark as watched, Download, Download audio only and Open in browser.
- `browse-sources`: the source picker narrows the search to some sources.

## How to get to it (user POV)

- Choose `Browse` in the top bar, type a query and press Enter.
- On desktop, type in the header field "Search your sources" and press Enter.
- In a result card, choose the `More` (⋮) button.

## Driving it with journey.sh

Preconditions:

- `seed showcase` (installs the fake-channel extension, which answers `cats`).

- **Search.** Open Browse and search. Commands: `click Browse`, `submit cats`, `expect-card cats 1`, `shot results`. Shows the "Channels" row with "Shorts Only" and cards "cats 1" to "cats 4", including `[live]` and `[videos]` variants.
- **Result menu.** Commands: `desc More`, `shot more-menu`. The menu headed "cats 1 / Shorts Only" lists "Subscribe to Shorts Only".
- **Open a result.** `card cats 1` opens the player (see player.md).
- **Proof.** `journeys/browse-subscribe.journey` covers search and menu, and goes on to subscribe.

## Gotchas

- "Fake Live: signature check failed" and "Fake Tube: signature check failed" always show under Sections. The showcase installs those two with dummy signatures, so the lines are seed noise, not a regression.
- `desc More` clicks the **first** `More` on screen, which is the first card in tree order ("cats 1").
- `browse-header-search` is not in a starter journey yet. On desktop the header field is the first text field and `type` targets the last, so it needs a new journey command before a journey can prove it.
- Searches run the real extension JS offline against fixture data. A query the fixture doesn't know returns nothing.
