# 0006: Media links and an optional, privacy-preserving media graph service

Status: accepted

## Context
Followed things are varied: a creator has a main and a clips channel and streams elsewhere; a series has comic and novel adaptations; the same manga is published on two sources, each missing chapters. The user wants to join any of these into one view, including things they do not follow, and to share that knowledge, get suggestions and keep a tracker account. Existing catalogues cannot be the base: AniList forbids use as a data store, MyAnimeList licenses personal non-commercial use, no open dataset maps episodes to chapters, and Wikidata leaves out most online creators. A service must never learn which extensions and sources a user has.

## Decision
### Media links (local, always available)
- A **media link** joins two or more members (a channel or a series on any source and content type, followed or not) into one page and one row. A member can be in several media links, and one source can have several members. Linking never merges media links.
- Members are keyed by source, kind and id with cached name, avatar, url and type. They have no foreign key to subscriptions: a member is **followed** when a subscription with that key exists. Refresh, notifications, mute, always-archive and the Feed stay per subscription. An unfollowed member lives on the page only (fetched when opened, cached) and is not in the Feed, Updates, notifications or groups. A media link left with fewer than two members goes away only when the user removes a member.
- The page has a header (name, avatar, member chips, rename, preferred source, edit members), a **Continue** button per series member with history, and tabs: Recent (all members merged, newest first) and one per member in member order. "Add to media link..." is on every subscription row and every channel, series and Browse card.
- **Copies.** Channels match videos as linked-creator matching does; series of the same content type on different sources match entries by `EntryRef.number`, ignoring sections. Same-source members never match, and an adaptation is not a copy. Copies show once from the preferred source (the link's pick, else the Source order). Videos share position and finished mark; series entries share only the finished mark. A matched entry is not news. `feed_matches` is keyed by media link and item.
- **Suggestions** come only from subscriptions: channel pairs with similar names and 3 or more matching videos, series pairs with similar titles (a same-source pair must differ in type). A dismissed pair is never suggested again, and accepting opens the picker preselected.
- Groups hold a media link only when ticked explicitly (their followed members' items join; a subscription ban wins). Subscriptions lists a media link as one row, and a subscription in any media link is not listed alone. Watch stats count a subscription under its oldest media link.
- Tables: `media_links`, `media_link_members`, `group_media_links`, and `external_ids` (local key to `scheme:id`, with origin url, extension, user or service, and whether confirmed). They sync with Subscriptions and groups and are backed up. Match groups are recomputed per device.
- Extensions can declare `Creator.externalIds` and `Series.externalIds` (schemes `youtube`, `twitch`, `mal`, `anilist`, `tmdb`, `tvdb`, `imdb`, `mangaupdates`, `isbn`, `wikidata`; normalised by the host), used locally and for hash lookups only.

### The service (`pokuar`, its own repository, optional)
The app has no client for the service yet: no sign-in, hash lookup, contribution or account tracker exists in the code. Suggestions in the app come from local matching only. What the app commits to when the client is built:

- The app stays complete without an account or network. Each service feature is switchable and off until the user signs in; the instance URL can be changed, and nothing contacts the default instance before opt-in (the PRD principle "no required server").
- **Catalogue.** Its own, populated by users: works with editions and numbered entries, people, online creators, typed relations (adaptation, sequel, clips channel...) and **coverage** (which entries cover which, for cross-type Continue). Edits are reviewed with votes and history. Server code is AGPL, facts are CC0 with public dumps, and it seeds only from CC0-compatible sources. MyAnimeList, AniList, TMDB and IMDb ids are references only.
- **Never sent:** extension, source or item ids, URLs of unofficial sources, history or watch sessions.
- **Lookups** by canonical id send only a hash prefix of `SHA-256(scheme:id)` (4-6 hex digits, set by the server from catalogue size); the server returns every record under it and the app matches locally. Works with no canonical id use a **confirmed search**: a prefilled, editable query on the user's tap.
- **Suggestions** arrive with their evidence and are never applied on their own. Proposals send canonical ids, relation type and titles only, and go through review.
- **Tracker.** Records keyed by the service's work id, with the same fields as local tracking, delta pull with tombstones, rows end-to-end encrypted with an account-held key. Anonymous public-score votes are sent only on opt-in.
- Sign-in works on any instance (OAuth dynamic client registration); the Kotlin client is generated from the service's OpenAPI contract.

## Alternatives
- **Keep linked creators plus a separate linked work:** two pages, group paths, backup and sync shapes for one idea.
- **Members must be followed:** forces following and muting what the user only glances at.
- **Seed from AniList, MyAnimeList or TMDB, or use Wikidata as the catalogue:** forbidden or too sparse.
- **Plain ids or automatic title search on follow:** tells the service exactly what is followed.
- **Plain server-side tracker rows:** the server could read histories.

## Consequences
- A user without the service loses nothing. Sources without canonical ids need one confirmed search per work.
- The service is its own product with hosting, moderation and a privacy policy.
- An item in two media links can show copies from both.
- A change to media-link tables is a database version and backup format bump, and peers sync only at the same version.
