# 0097: AniList and MyAnimeList write-only sync

Status: accepted, 2026-11-27. Issue #182. Builds on [0070](0070-tracking-lists.md), [0072](0072-media-graph-service.md), [0087](0087-importing-a-mihon-backup.md).

## Context
Tracking lists (ADR 0070) were built to sync with AniList and MyAnimeList later. ADR 0072 made them opt-in integrations under Settings > Integrations with OAuth login, and the sync write-only. This ADR fixes the details the four plans of #182 share.

## Decision
- **Client ids from build config.** Gradle properties or `local.properties` keys `anilist.clientId.desktop`, `anilist.clientId.android`, `mal.clientId.desktop`, `mal.clientId.android` (env `ANILIST_CLIENT_ID_DESKTOP` and so on in CI) are generated into `TrackerClientIds`. A blank id hides that service on that platform. No client secret is ever used (AniList implicit grant; MyAnimeList PKCE).
- **Redirects.** Desktop: loopback `http://localhost:47615/callback` (fixed, as both services want the exact URI registered). Android: `tyba://anilist-auth` and `tyba://mal-auth`. One client per platform, because AniList takes one redirect per client.
- **AniList:** implicit grant (`https://anilist.co/api/v2/oauth/authorize?client_id=..&response_type=token`); the token arrives in the redirect's fragment and lasts a year. GraphQL at `https://graphql.anilist.co`. Writes use `SaveMediaListEntry` with `scoreRaw` (0-100, so tyba's score needs no conversion).
- **MyAnimeList:** authorization code with PKCE `plain` (the only method MAL supports), token at `https://myanimelist.net/v1/oauth2/token`, with a refresh token. API v2 at `https://api.myanimelist.net/v2`. Writes use `PATCH /anime/{id}/my_list_status` or `/manga/{id}/my_list_status` (comics use manga), score 0-10.
- **Status mapping** (ADR 0070): CURRENT, PLANNED, COMPLETED, PAUSED, DROPPED, REPEATING map to AniList CURRENT, PLANNING, COMPLETED, PAUSED, DROPPED, REPEATING; to MAL watching or reading, plan_to_watch or plan_to_read, completed, on_hold, dropped; REPEATING is watching or reading with is_rewatching or is_rereading true.
- **Tokens are device-only prefs**, never in a backup (not even with Secrets) and never synced. Each device signs in on its own. A signed-in device pushes changes from every device, since tracked rows sync.
- **Write-only push.** Per linked work: status, score when set, progress, rewatch count, dates when set. Only confirmed links are pushed. On the first push of a work the Mihon tracker record (#173) fills what tyba lacks (score, dates) and progress never goes below it; after that, tyba's row alone. The user's display name is the only thing read, to show who is signed in.
- **Linking** is a confirmed search (ADR 0070, 0072): the user taps Link, edits the prefilled title and picks a result.

## Consequences
- A build without client ids simply has no tracker login.
- Nothing a tracker holds is ever read back into tyba.

## Update (2026-11-28): errors and state
- AniList's authorize URL carries a `state` that the redirect must echo; a redirect without it, or with another, is refused and the sign-in keeps waiting.
- Only a 401 or an "Invalid token" error signs the user out. Every other tracker error leaves the account alone.
- A work the tracker refuses (a removed media id, a 400) is skipped and tried again on the next change; the rest of the pass goes on.
- A 429, a 5xx or a network error stops the pass, which the runner retries with backoff (#371).
