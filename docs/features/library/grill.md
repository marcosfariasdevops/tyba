# Library batch (build order step 4): grill

Scope: subscriptions, merged feed, RSS/OPML, imports, backup ([PRD](../../PRD.md) § Library), plus user-created subscription groups.
Base branch: `feat/library` (finished into `dev` after the last wave).

## Decisions

1. **Group = channel list + optional saved filters.** A group holds a list of subscriptions, and optionally a set of content types (video/live/podcast) and a set of sources. An item is in the group when its channel is in the list AND its type is in the types AND its source is in the sources. An empty set means "any" (a group with no channels and types={podcast} is a valid "Podcasts" group).
2. **A channel may be in several groups.** No block or confirm. The group editor shows "also in: X, Y" under a channel that is already in other groups, and the subscription list shows each channel's groups.
3. **Where groups show.** A chip row at the top of the Subscriptions feed: "All", then each group in user order. Below it, type and source chips narrow the selected group further (AND). A "Groups" screen under Library creates, renames, edits, reorders and deletes groups.
4. **YouTube imports without a YouTube extension.** Imported subscriptions (Takeout `subscriptions.csv`, FreeTube, NewPipe) are stored with source id `youtube` and the channel id. They show as "no extension installed" and start refreshing once an extension with id `youtube` is installed (step 7).
5. **Imported groups.** FreeTube profiles and NewPipe channel groups become tyba groups (channel list only, no filters). OPML export writes each group as a nested `<outline>` folder; OPML import maps folders to groups.
6. **Refresh** on app start and on pull-to-refresh. No background refresh in this step (WorkManager later).
7. **UI in this step:** the feed with chips, the Groups screen, the subscription list (unsubscribe, set groups), add podcast/RSS by URL, and in Settings: import, OPML export, backup/restore, auto-backup folder, extension repos, PeerTube instances (ADR 0005 grants). Subscribing to an extension creator from search/creator pages waits for the Browse screen.
8. **Storage: Room on SQLite** (bundled driver, KMP), per ADR 0001. Groups and group membership are tables. PostgreSQL was considered and rejected: it is a server and cannot be embedded on Android; the PRD says no server. The backup is gzipped JSON built from the tables and includes groups.

## Assumptions (planner applies)

- Backup JSON has a `version` field; restore replaces the library after a confirm.
- Feed merge order: `publishedAtMillis` descending, items without a date last; dedupe by (source, item id).
- One subscription per (source, creator id), per PRD.
- Unit tests in `:core` for feed merge, group filtering, RSS/OPML parse, each import format, backup round trip. No UI tests (PRD).
