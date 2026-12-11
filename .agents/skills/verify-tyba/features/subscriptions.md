# Subscriptions and groups

A user subscribes to a channel from Browse (or a channel page), can put it into groups at the same time, and finds it on the Subscriptions screen, where group and category chips filter the list.

## Sub-features

- `sub-from-result`: "Subscribe to <channel>" in a result's menu opens a dialog with group checkboxes and a "New group" field.
- `sub-list`: Subscriptions lists every channel with its source and category icons.
- `sub-group-chip`: a group chip (`Retro`, `Podcasts`, `Night shift`) narrows the list.
- `groups-manage`: `Groups` → `Manage groups` edits groups.

## How to get to it (user POV)

- Browse → search → a result's `More` → "Subscribe to <channel>".
- Feed top bar → `Subscriptions` (a labelled button on desktop, an icon on a phone).
- Subscriptions → `Groups` / `Manage groups`.

## Driving it with journey.sh

Preconditions:

- `seed showcase`. "Shorts Only" is not subscribed yet, and group "Retro" exists.

- **Open the dialog.** Commands: `click Browse`, `submit cats`, `desc More`, `click Subscribe to Shorts Only`, `expect Add to groups`. The dialog "Subscribe to Shorts Only" shows checkboxes Retro, Podcasts and Night shift, a New group field, and Cancel and Subscribe buttons.
- **Pick a group and subscribe.** Commands: `click Retro`, `shot subscribe-dialog`, `click Subscribe`, `absent Add to groups`. The dialog closes.
- **Second view.** Commands: `click Feed`, `subscriptions`, `expect Shorts Only`, `shot subscriptions`, then `click Retro`, `expect Shorts Only`, `shot retro-group`. "Shorts Only · Fake Channel · every ~1 h" shows under All and under Retro.
- **Stored.** `sql.py build/verify/<run> "SELECT name, source FROM subscriptions WHERE creatorId='fc-shorts'"` returns one row. `"SELECT g.name FROM group_members m JOIN user_groups g ON g.id=m.groupId WHERE m.creatorId='fc-shorts'"` returns `Retro`.
- **Proof.** `journeys/browse-subscribe.journey` (proven 2026-11-22: PASS, both DB rows present).

## Gotchas

- `subscriptions` only works from the Feed, because the button lives in the Feed's top bar. From Browse, run `click Feed` first.
- `expect Shorts Only` passes in Browse too, since the Channels row shows that name. Assert it only after you have navigated to Subscriptions.
- The start-up refresh is off in journeys, so a new subscription gets no uploads in the Feed. Upload fetching is a live-path claim.
