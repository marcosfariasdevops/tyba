# 0006: Media links and an optional, privacy-preserving media graph service

Status: accepted

## Context
Followed things are varied: a creator has a main and a clips channel and streams elsewhere; a series has comic and novel adaptations; the same manga is published on two sources, each missing chapters. The user wants to join any of these into one view, including things they do not follow, and to share that knowledge, get suggestions and keep a tracker account. Existing catalogues cannot be the base: AniList forbids use as a data store, MyAnimeList licenses personal non-commercial use, no open dataset maps episodes to chapters, and Wikidata leaves out most online creators. The service must never learn which extensions and sources a user has.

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
- The app is complete without an account or network. Signing in (Settings > Integrations) turns on suggestions, the tracker account and contributions, each switchable. The instance URL can be changed; nothing contacts the default instance until the user opts in. The PRD principle is "no required server".
- **Catalogue.** Its own, populated by users, with full records: works with editions, seasons or volumes and numbered entries, titles per language, people and organisations with roles, online creators with platform accounts, typed relations (adaptation, sequel, prequel, spin-off, remake, same creator, clips channel), and **coverage** (entry ranges, such as E1 covers Ch. 1-3; filler marked). Edits are reviewed MusicBrainz-style with votes, auto-approval for trusted accounts, moderators, history and revert. Server code is AGPL; facts are CC0 with public dumps; covers and synopses keep their uploader's licence and stay out of the dumps. It seeds only from licence-compatible CC0 sources (Wikidata, MusicBrainz core, Discogs dumps, Open Library facts, BookBrainz core, national libraries). MyAnimeList, AniList, TMDB and IMDb ids are references only. Every value carries a source, and the user picks a preferred one (official, editorial, third party) shown beside a synopsis.
- **What the app never sends:** extension, source or item ids, URLs of unofficial sources, history or watch sessions.
- **Lookups** by canonical id send only a hash prefix of `SHA-256(scheme:id)` (length 4-6 hex digits, set by the server from catalogue size). The server returns every record under it, with relation summaries embedded so no follow-up reveals the id, and the app matches locally. Lookups are unauthenticated and background ones get jitter.
- **Confirmed search** covers works with no canonical id: a prefilled, editable query on the user's tap, and the local mapping stays on the device.
- **Suggestions** arrive as Suggested links with their evidence and are never applied on their own. Coverage enables cross-type Continue (for example, "the anime ended at Ch. 52: read from Ch. 53"). Proposals ("Send this link") send canonical ids, relation type and titles only, and go through review.
- **Tracker.** Records are keyed by the service's work or abstract entry id, with the same fields as local tracking (scores 0-100), personal tags and lists, delta pull with tombstones and newer-update conflict resolution. Rows are end-to-end encrypted with a key held by the account (passkey PRF or passphrase, plus a recovery key) and re-keyed on entity merges. Only if the user opts in are anonymous public-score votes sent, with Privacy Pass tokens, per-work pseudonyms and delayed batches.
- **Sign-in on any instance** uses OAuth dynamic client registration or a client-id metadata document. The Kotlin client is generated from the service's OpenAPI contract and published to the package registry.

## Alternatives
- **Keep linked creators plus a separate linked work:** two pages, group paths, backup and sync shapes for one idea.
- **Members must be followed:** forces following and muting what the user only glances at.
- **Seed from AniList, MyAnimeList or TMDB, or use Wikidata as the catalogue:** forbidden or too sparse.
- **Plain ids or automatic title search on follow:** tells the service exactly what is followed.
- **Download the whole index, or move device sync to the account:** stale and large, or duplicates sync and puts every minute watched on a server.
- **Plain server-side tracker rows:** the server could read histories.
- **Map progress across an adaptation by hand:** no source of truth.

## Consequences
- A user without the service loses nothing. Sources without canonical ids need one confirmed search per work.
- The service is its own product with hosting, moderation and a privacy policy (LGPD, GDPR).
- An empty catalogue means sparse early suggestions. An item in two media links can show copies from both.
- A change to media-link tables is a database version and backup format bump, and peers sync only at the same version.
