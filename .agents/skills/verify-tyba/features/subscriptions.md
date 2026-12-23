# Subscriptions and groups

A user subscribes to a channel from Browse (or a channel page), can put it into groups at the same time, and finds it on the Subscriptions screen, where a search and the filter editor narrow the list by media, group, source, category, upload frequency and status.

## Sub-features

- `sub-from-result`: "Follow <channel>" in a result's menu opens a dialog with group checkboxes and a "New group" field.
- `sub-list`: Subscriptions has a card per channel and media link with its avatar, what is new, the bell and a menu, which opens with the source, how often it posts and the categories.
- `sub-group-filter`: a group (`Retro`, `Podcasts`, `Night shift`) included in the filter editor narrows the list, and shows as an applied chip.
- `groups-manage`: `More options` → `Manage groups` edits groups.

## How to get to it (user POV)

- Browse → search → a result's `More` → "Follow <channel>".
- Feed top bar → `Subscriptions` (a labelled button on desktop, an icon on a phone).
- Subscriptions → `More options` (tag `subs-more`) → `Manage groups`.

## Driving it with journey.sh

Preconditions:

- `seed showcase`. "Shorts Only" is not subscribed yet, and group "Retro" exists.

- **Open the dialog.** Commands: `click Browse`, `submit cats`, `desc More`, `click Follow Shorts Only`, `expect Add to groups`. The dialog "Follow Shorts Only" shows checkboxes Retro, Podcasts and Night shift, a New group field, and Cancel and Follow buttons.
- **Pick a group and subscribe.** Commands: `click Retro`, `shot subscribe-dialog`, `click Follow`, `absent Add to groups`. The dialog closes.
- **Second view.** Commands: `click Feed`, `subscriptions`, `expect Shorts Only`, `shot subscriptions`, then `click Filters`, `click Retro`, `click Apply`, `expect Shorts Only`, `shot retro-group`. The card of "Shorts Only" shows with no filter and with only the group Retro shown; its source and how often it posts are in its menu.
- **Stored.** `sql.py build/verify/<run> "SELECT name, source FROM subscriptions WHERE creatorId='fc-shorts'"` returns one row. `"SELECT g.name FROM group_members m JOIN user_groups g ON g.id=m.groupId WHERE m.creatorId='fc-shorts'"` returns `Retro`.
- **Proof.** `journeys/browse-subscribe.journey` (checks both DB rows).

## Gotchas

- `subscriptions` only works from the Feed, because the button lives in the Feed's top bar. From Browse, run `click Feed` first.
- `expect Shorts Only` passes in Browse too, since the Channels row shows that name. Assert it only after you have navigated to Subscriptions.
- The start-up refresh is off in journeys, so a new subscription gets no uploads in the Feed. Upload fetching is a live-path claim.
