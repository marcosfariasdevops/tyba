# Tyba verification map

This directory is the maintained list of Tyba's user-facing features and how to prove each one. Read this index, pick the feature file, then run or adapt its journey with `../scripts/journey.sh`. SKILL.md has the command reference.

## Baseline preconditions

- A journey seeds its own throwaway library, `seed showcase` by default (see SKILL.md, Seed data), and runs at `size desktop`, 1440×900, unless the file says otherwise.
- Each run owns `build/verify/<run>/`. Journeys may be started side by side: those of one worktree run one after another on `build/verify/journey.lock` (they hand their request to Gradle through one file, `build/verify/journey-request.properties`), and Gradle queues all of them on `/tmp/tyba-gradle.lock`.
- A live check runs only on an instance that `live.sh start <name>` started and that `live.sh doctor <name>` reports as up. Never use the user's own Tyba window.

## Driving conventions

- Move through the app by what the user sees: visible text (`click`), icon descriptions (`desc`), card titles (`card`). Read the handle names from a `shot`'s `.tree.txt`; don't guess them.
- Labels are English unless the journey switched the language. After a switch, use the translated labels, for example `设置` for Settings.
- Copy commands literally. Labels with an ellipsis use the real character: `Save to playlist…`.

## Proof and skip reporting

- Report the run dir, the transcript's PASS line, and the PNGs that show the action and the result.
- For a mutation, add a second view in the app and a `sql.py` query on `library.db`.
- Name the stand-in when a claim touches it: the fake engine for playback, the fake download host for downloads, offline start-up for refresh. Hand those to the live path or to the user's test of a GitHub release, and never report them as verified by a journey.
- If an entry point can't be reached, report the command tried and the missing precondition. Do not prove it through another entry point and call it covered.

## Feature entry contract

Each feature file starts with an H1 and one paragraph on the user-visible behaviour, followed by exactly four H2s in this order: `Sub-features`, `How to get to it (user POV)`, `Driving it with journey.sh` (opening with `Preconditions:`, then labelled bullets that pair a user action, its journey commands and what must show), and `Gotchas`.

## Features

- [Browse and search](./browse-search.md): searching your sources, the results grid, a result's menu.
- [Subscriptions and groups](./subscriptions.md): subscribing from a result into a group, the Subscriptions screen, its filters. **Proven end to end** (`journeys/browse-subscribe.journey`).
- [Feed](./feed.md): the seeded feed, group and type chips, the filter sheet, layout.
- [Library](./library.md): Queue, History with Stats, Bookmarks, Downloads, Playlists.
- [Player](./player.md): opening an item, Like, Save to playlist, the side tabs.
- [Comic reader](./reader.md): opening a chapter, spreads and right to left, the vertical column, resume and the next chapter. Its seed also holds the media-link fixtures (see browse-search.md): three works titled "Fixture Comic" across fake-channel and fake-sources, and the clips channel "Fake Channel Clips".
- [Media links](./media-links.md): suggestions, making a media link with an unfollowed member, Recent, Continue per series, copies from the preferred source, a group with a media link ticked. **Proven end to end** (`journeys/media-links.journey`).
- [Settings](./settings.md): extension pages, language switch, the other categories.

## Journeys outside a feature file

These starters in `journeys/` belong to a feature but are not walked through in its file; each carries a header comment saying what it checks.

- `browse-search-desktop.journey`, `browse-search-phone.journey`: the adaptive Browse search (a full-screen search view on a phone, a docked dropdown on desktop). Feature: Browse and search.
- `feed-adaptive-desktop.journey`, `feed-adaptive-tablet.journey`, `feed-adaptive-phone.journey`: the Feed's navigation, chips and `View` menu at each window size. Feature: Feed.
- `series.journey`, `series-continue.journey`: a series from Browse's "Latest episodes" section, adding it to the library and following it, then Start watching and Continue on its page (docs/library.md). Feature: Library.
- `tracking-desktop.journey`, `tracking-phone.journey`: adding a series to the library from its page, marking an episode watched and finding it in Library's lists and Statistics (docs/library.md). Feature: Library.
- `onboarding.journey`: the introduction on a new library (`seed first-run`): each step, installing an official source, landing on Browse and searching it (docs/ui.md). Feature: The introduction.
- `import-other-apps.journey`: a made-up file of each app that can be imported, one after the other on a new library (docs/backup.md). Feature: Settings.
- `perf-*.journey`: frame and heap timings, described in SKILL.md under Evidence.
