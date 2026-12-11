# 0072: An optional media graph service: suggested links, a tracker account and an open catalogue

Status: accepted, 2026-11-23, amended by [0161](0161-pokuar-media-graph-amendments.md). Issue #150. Builds on [0071](0071-media-links.md) (media links) and [0070](0070-tracking-lists.md) (tracking). Relaxes the PRD's "No server" principle to "no required server", in the way [0007](0007-third-party-integrations.md) admits opt-in services, detailed by [0097](0097-anilist-and-myanimelist-write-only-sync.md) (AniList and MyAnimeList login and push).

## Context
Media links (0071) are made by hand on each device, and suggestions only compare what the user already follows. The user wants the knowledge to be shared:
- following a YouTube channel should already show that the creator has a clips channel and a Twitch channel;
- a series should show its comic and novel adaptations, its author, artists and studio;
- a series should say which chapters each episode covers.

The user also wants a real tracker account. Existing catalogues cannot be the base:
- AniList's terms forbid using its API as a data store and forbid mass collection.
- MyAnimeList licenses personal, non-commercial use.
- No open dataset maps episodes to chapters.
- Wikidata leaves out most online creators.

The app must also never tell a server which extensions and sources a user has, since some are takedown targets ([0003](0003-extension-trust.md), and the PRD keeps `tyba-extensions` apart for this reason).

## Decision

### An optional integration
- The app stays complete without an account or a network. Media links, tracking, device sync and every screen work as before.
- Signing in to the service (Settings › Integrations) turns on suggestions, the tracker account and contributions. Each one can be switched off on its own.
- The instance URL can be changed. The project hosts the default instance, and nothing contacts it until the user turns the service on.

### The service (its own repository and PRD)
- **An own catalogue, populated by its users.** No data is imported from MyAnimeList, AniList, TMDB, IMDb or similar. Their ids are stored only as **references**, so that one work exists once and each record links out to them.
- **Full records**:
  - works with editions, seasons or volumes and numbered entries;
  - titles per language, type, year, synopsis, cover and genres;
  - people and organisations, with their roles;
  - online creators, each with their platform accounts;
  - typed relations: adaptation, sequel, prequel, spin-off, remake, same creator, clips channel.
- **Coverage**: entry ranges between two works or editions. For example, E1 covers Ch. 1–3, and E3 covers part of Ch. 5. Anime-only and filler entries are marked.
- **Edits** follow the MusicBrainz model:
  - an edit stays open for a period or until enough votes;
  - accounts whose edits are accepted gain auto-approval for simple edits;
  - moderators settle disputes and review images;
  - every edit has a history and can be reverted.
- **Licences**:
  - Server code is AGPL.
  - Facts (records, relations, coverage, reference ids) are CC0, with public dumps.
  - Covers and synopses are stored with the licence their uploader gave, and are left out of the CC0 dumps.
- **A tracker account.** One record per canonical work holds the same fields as 0070: status, score, progress, dates, rewatch count and notes. Fine-grained history, video positions, the queue and settings stay on the devices, under device sync (0028).

### What the app sends, and what it never sends
- **Never sent**:
  - extension ids, source ids or item ids from a source;
  - URLs of unofficial sources;
  - history rows or watch sessions.
- **Lookups by hash prefix.** A channel or series whose canonical id is known locally is looked up by the first 5 hex digits of SHA-256(`scheme:id`), as in k-anonymity range queries. The service returns every record under that prefix, and the app matches locally. The service never learns the exact id.
  - Official platform ids come from the item's own URL (a YouTube channel id, a Twitch login).
  - An extension can also declare them (see below).
- **Confirmed search.** A work with no canonical id is matched only when the user taps *Find on <service>*. The search text is prefilled with the title, the user can edit it before sending, and the user picks the record. The mapping from the local item to the record stays on the device.
- **Tracker records** are keyed by the service's work id. A conflict is resolved by the newer update, as in 0070.
- **Proposals.** With contributions on, the app offers *Send this link* for a media link whose members all have canonical ids. It sends those ids, the relation type and the titles, and nothing about sources. The proposal goes through review like any edit.

### Suggestions
- When the user follows something, and once in the background for existing subscriptions, the app looks the item up. The service's relations then reach the app as **Suggested links** with the evidence "from <service>" (the relation type and the record). They are never applied on their own, as [0040](0040-linked-creator-matching.md) requires. Dismissed pairs are remembered as before.
- A suggested member that is not followed is offered as an unfollowed member (0071). A suggestion can name a work the user cannot open from any installed source. It then shows as "not on your sources" and can still be added as a reference member.
- Coverage turns on cross-type Continue, for example "The anime ended at Ch. 52: read from Ch. 53". 0071 leaves out mapping progress across an adaptation. With coverage from the service, this is possible.
- People and organisation pages come later in the app, from the service's records.

### External ids on the device (with 0071)
- The `external_ids` table maps a local key (a media link member, a tracked work or an entry) to `scheme:id`. It also stores where the mapping came from (url, extension, user, service) and whether the user confirmed it.
- It replaces 0070's planned tracker link table, so tracking, media links and the service share one table. It syncs with *Subscriptions and groups* and is backed up.
- **Extension API (additive, the version after 1.26.0).** `Creator.externalIds` and `Series.externalIds` are optional maps from scheme to id. Known schemes: youtube, twitch, mal, anilist, tmdb, tvdb, imdb, mangaupdates, isbn, wikidata and the service's own.
  - The app uses them only locally and for hash lookups.
  - The source and the extension that declared an id are never sent.
- **Write-only external trackers.** A user can connect MyAnimeList or AniList. Progress is pushed to them using the reference id, and nothing is read back from them. This narrows 0070's two-way plan.

## Alternatives
- **Seeding the catalogue from AniList, MyAnimeList or TMDB.** Their terms forbid or restrict it, and the catalogue would depend on them.
- **Wikidata as the catalogue.** Its facts are CC0, but its notability rules leave out most creators, clips channels and coverage. It stays one reference scheme among the others.
- **Sending plain ids, or titles automatically on follow.** Either one tells the service exactly what the user follows, and an automatic title search confuses works with the same name.
- **Downloading the whole index.** Nothing would leave the device, but every device would store a large index that goes stale.
- **Moving all sync to the account.** It would duplicate device sync and put every minute watched on a server.
- **Sending links automatically.** That brings more data, more noise and more exposure. Reviewed proposals keep the catalogue clean.

## Consequences
- The PRD principle becomes "no required server": accounts exist, but only for this opt-in service.
- The app gains a client (lookups, search, the tracker, proposals) and an Integrations entry. The service is its own product, with its own repository, PRD, hosting, moderation and privacy policy (LGPD and GDPR: account data, IP logs).
- A user without the service loses nothing they have today.
- Sources without canonical ids depend on a confirmed search, a one-time tap per work.
- Starting from an empty catalogue is the main risk. Early suggestions will be sparse until users contribute.
