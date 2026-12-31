# Drive

A journey is a text file with one command per line. `#` starts a comment, and so does ` #` after a command. Optional header lines come first: `size phone|tablet|desktop` (default desktop: 1440×900; phone is 411×891 at 2x) and `seed showcase|showcase+bulk|showcase+chapter|showcase+upcoming|empty|first-run` (default showcase; `showcase+bulk` adds 600 feed uploads for a long scroll; `showcase+chapter` adds a finished 3-page download of Fixture Comic chapter 1, for the offline reader; `showcase+upcoming` adds follows with a release rhythm each, for the Feed's Upcoming; `empty` seeds nothing; `first-run` is a new library that opens with the introduction and shows the one-time hints, with an offline stand-in for the official repo, `OfflineOfficialRepo` in `testing`, that offers fake-channel). Every action waits up to 5 s for its target and fails the run if the target never appears.

| Command | Does |
|---|---|
| `click <text>` | Clicks the first clickable node whose text is exactly `<text>` (buttons, tabs, chips, menu items, list rows) |
| `desc <description>` | Clicks the node with that content description (icon buttons: `More` on a card, `More options` on a bar, `View`, `Back`; FABs by `tag create-fab`) |
| `card <title part>` | Clicks a media, channel or playlist card. Cards carry their title in the merged content description, not in text |
| `tag <testTag> [n]` | Clicks by test tag (`chips-more`, `subs-more` for the overflow of Subscriptions, `key-add-<Action>`, `key-recorder`); with `n`, the n-th node with that tag (`tag link-tab-member 2`) |
| `nth <n> <text>` | Clicks the n-th clickable node whose text is exactly `<text>` (several `Link` buttons) |
| `more <title part>` | Opens the `More` menu of the card whose description contains the text |
| `type <text>` / `submit <text>` | Types into the last text field on screen; `submit` also presses Enter |
| `pick <file>` | Names the file that the next import gets when it asks for one, since a journey cannot reach the system's picker: a file of `harness/fixtures/imports`, a folder there as the zip of its files, an `.sql` file as the SQLite database it makes, or `mihon.tachibk`, the backup that the tests read |
| `clear` | Empties the last text field (a prefilled search) |
| `fill <label>\|<text>` | Types into the field labelled `<label>` when a form has several (a group's `Name`) |
| `settings [category]` | Opens Settings (gear or rail item), then a category by its full title, such as `Sources & extensions`, `Content & languages`, `Devices, sync & backup` or `About & diagnostics`; `click` opens a page inside it (`click Backup`, `click Keyboard shortcuts`) |
| `library <section>` | Library tab (Back to the section list first on a phone), then `All` (on a phone, `tag library-tile-WORKS`), a type of media such as `Music`, `Queue`, `History`, `Bookmarks`, `Downloads` or `Playlists` |
| `history-stats` | History's `Stats` page, from the overflow menu of its bar |
| `subscriptions` | Subscriptions, from the **Feed** top bar or, on a phone, its overflow (run `click Feed` first when elsewhere) |
| `chip <label>` | A section chip of a source's page in Browse, opening its More chip (`chips-more`) when needed. The filters of the Feed and of Subscriptions are in their editor (`tag feed-filter-action`) |
| `scroll <text>` | Scrolls the list that holds `<text>` (a text, or part of a card's description) until it shows |
| `expect <text>` / `expect-card <title part>` (alias `expect-desc`) | Fails unless the text or card shows within 5 s |
| `absent <text>` | Fails if any text or description still contains it |
| `holds <testTag> <text>` / `lacks <testTag> <text>` | Fails unless a node with that tag has, or if one has, the text in a part of its texts or descriptions (`holds downloads-chapter 3 pages`) |
| `ctrl-k` | Presses Ctrl+K (opens Browse and its search) |
| `custom <testTag> <label part>` | Runs the custom accessibility action whose label contains the text, on the node with that tag (a reorderable row's `Move … up`, since a journey cannot drag) |
| `slide <testTag> <value>` | Sets a slider to a value through its accessibility action (the library dialog's `score-slider`: 0 is no score, then the scale's steps) |
| `middle` | Clicks the middle of the window (the comic reader shows or hides its bars) |
| `hover` | Moves the mouse over the middle of the window (brings back the player's hidden controls) |
| `key <name>` | Presses a key on the window: `Right`, `Left`, `Down`, `Up`, `PageDown`, `PageUp`, `Space`, `Home`, `End`, `Escape` (the comic reader turns pages with them) |
| `wait <ms>` | Advances the UI clock |
| `frames <label> <text>` | Clicks the tab or button with that text and times each of the next 60 frames (composition, layout and drawing) under `<label>` |
| `frames-card <label> <title part>` | The same for a media card (opening the player) |
| `fling <label> <n>` | Scrolls the largest list `n` times by most of its height and times each frame under `<label>`; a negative `n` scrolls back up |
| `turns <label> <key> <n>` | Presses the key `n` times and times each page turn's frames under `<label>` (the comic reader) |
| `heap <label>` | Records the heap in use after a full collection and the process's resident memory (Skia keeps decoded images outside the heap) |
| `shot <label>` | Writes `NN-<label>.png` and `NN-<label>.tree.txt` (the semantics tree with every text, description, role and action) |

Finding handles: after any `shot`, `grep -n "Text = \|ContentDescription = " build/verify/<run>/NN-<label>.tree.txt` lists what you can click. Starter journeys are in `journeys/`; `features/README.md` maps each to its feature file, and `features/` lists, per feature, the paths and the seed data they rely on.

Seed data (`seed showcase`, from `testing/src/jvmMain/kotlin/Showcase.kt`): subscriptions such as "Retro Bytes", "Linus Tech Notes" and "Fake Channel"; groups "Retro", "Podcasts" and "Night shift"; and feed, history, bookmarks, queue, downloads and playlists, including "Retro computing", "Synced starters", "Liked" and "Disliked". The fake-channel extension answers Browse searches: `cats` returns "cats 1…4", made by the unsubscribed channel "Shorts Only". Its media-link fixtures (three works titled "Fixture Comic" and the channel "Fake Channel Clips") are described once, in [features/media-links.md](features/media-links.md).

Steps run on the Swing event thread, as the App does, because zoomimage (the comic reader's zoom) refuses any other thread on desktop.

To check something no journey command covers (a key chord, a hover), add a command to `app/desktopApp/src/test/kotlin/verify/Journey.kt` (`step`). Build it on the helpers in `app/desktopApp/src/test/kotlin/shots/ShotsNav.kt` so it stays a user action. Never call a repository from a journey.
