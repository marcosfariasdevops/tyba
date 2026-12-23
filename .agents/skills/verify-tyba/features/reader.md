# Comic reader

A comic chapter (docs/reader.md) opens in the reader instead of the player, from every place that plays an item. The reader covers the app with a top bar (work, chapter, actions) and a bottom bar (page slider, previous and next chapter, reading settings), pills from a medium window and docked on a phone, that a tap in the middle hides. Paged modes (left to right, right to left) pair pages into spreads on wide or landscape windows; the vertical mode is one column, capped and centred, with tall strips sliced. History and series rows read "Vol. 1 Ch. 1 · p. 3/6", and Continue reopens the chapter on its page.

## Sub-features

- `reader-open`: `Start reading · Vol. 1 Ch. 1` (or `Continue · …`) on a comic's series page, a chapter row, History, Queue.
- `reader-paged`: right to left (Fixture Comic's hint) and left to right; one page per screen on a phone, spreads on a desktop window; the cover and the wide scan stand alone.
- `reader-vertical`: the column, page gap none, small, large; the 800x12000 strips of Fixture Webtoon in slices.
- `reader-progress`: the page is written to history (`history.positionMillis` is the 0-based page, `durationMillis` the page count); Continue lands on it.
- `reader-next`: past the last page the next chapter opens; at the end of the work an end card shows. With chapters missing in between (the Fake Comics mirror goes 1, 3) the end page warns and waits for `Read next`; before the first page a start page names the previous chapter or says it is the first.
- `reader-player` (docs/player.md): what plays keeps playing under the reader, as a floating toolbar at the bottom end (`tag reader-player`) that tucks into a handle (`desc Show the player`).
- `reader-details` (#155): the page chip (`1 / 3`) while the bars are hidden (`middle` toggles them), the settings sheet's tabs (Reading, Layout, Display; docs/reader.md), its close button.

## How to get to it (user POV)

- `Browse`, the `Fake Channel` tile, its `Comics` chip (behind the filter overflow chip on a phone), then the `Fixture Comic` or `Fixture Webtoon` card, then `Read …` or a chapter row.

## Driving it with journey.sh

Preconditions:

- `seed showcase`, which installs the fake-channel extension with its comics and writes their page images locally (the journey runs offline). The fake-sources "Fake Comics" source serves a mirror of Fixture Comic; reach it from Browse by searching `Fixture Comic`. The fixture works are described in [media-links.md](media-links.md).

- **Spreads, right to left, resume, next chapter.** Commands: `journeys/reader-paged-desktop.journey` (the seeded history holds a page of chapter 1, so the page offers Continue; `key Home` goes to the cover): `key Left` turns forward, `desc Close the reader` leaves, `click Continue · Vol. 1 Ch. 1` comes back, `key End` then `key Left` goes past the last page. Must show: the cover alone, the spread with page 4 on the left of page 5 drawn reversed, the same spread after Continue, `Vol. 1 Ch. 2` in the top bar.
- **One page per screen.** Commands: `journeys/reader-paged-phone.journey`.
- **Vertical.** Commands: `journeys/reader-vertical.journey`: `desc Reading settings`, `click Vertical`, `desc Close reading settings`, `key PageDown`, then the gap (`click Layout` first: the gap is on the Layout tab).
- **Mihon details.** Commands: `journeys/reader-mihon-details.journey` on the Fake Comics mirror (`submit Fixture Comic`, `click Search everywhere`, `scroll` and `card Fixture Comic, Fake Comics`). Must show: the start page, the `1 / 3` chip, the sheet, the white surface, "1 chapter missing in between" with Read next, then `Vol. 1 Ch. 3 · Chapter 3`.
- **Downloaded chapter, offline.** Commands: `journeys/reader-chapter-download.journey` with `seed showcase+chapter` (a finished 3-page copy of Fixture Comic ch 1, the source has 6): `library Downloads`, `click Fixture Comic` on the shelf, `click Chapter 1`. Checked: the row (tag `downloads-chapter`) has "3 pages" and Delete, no menu and no Pin, and the slider ends on `p. 2/3`. Must show: the row "Chapter 1" with "3 pages · N MB", the reader on the noise-textured pages, with "2–3" and "3" around the page slider at the end.
- **Player toolbar.** Commands: `journeys/reader-player-desktop.journey` and `-phone`: play `Trending 1`, `key Escape`, open the chapter, `custom reader-player Tuck`, `desc Show the player`. Must show: the toolbar above the bottom bar, then above the page chip, the half bubble on the end edge, the toolbar back.
- **Proof in the DB.** `python3 -I scripts/sql.py build/verify/<run> "SELECT itemId, positionMillis, durationMillis, finished FROM history WHERE type='COMIC'"`.

## Gotchas

- zoomimage must run on the Swing event thread on desktop. The journey runs its steps there, with a Main dispatcher that runs worker resumptions on the test clock (`EventThreadMain` in `Journey.kt`); a test that opens the reader off that thread fails with "This method must be executed in the UI thread".
- The app stays in the semantics tree under the reader, so a `click` on a label the series page also shows can hit the page behind. Close the reader first.
- Every change in the sheet is saved for the open work (docs/reader.md); Settings > Reading holds the defaults, and Use defaults in the sheet drops the work's values.
- The settings are a panel beside the page from 976 dp and a full-height sheet below that; close them with `desc Close reading settings`, not `desc Close sheet`. Escape closes the panel, not the sheet.
- Keys go to the reader through `key <name>` (`Right`, `Left`, `Down`, `Up`, `PageDown`, `PageUp`, `Space`, `Home`, `End`, `Escape`).
- Pinch and touch-drag zoom are not proven here (no multi-touch on desktop). Android needs a device.
