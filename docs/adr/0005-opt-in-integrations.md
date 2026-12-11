# 0005: Third-party services are built-in, off by default and as private as the API allows

Status: accepted

## Context
Several public services help with media without being content sources: SponsorBlock and DeArrow (crowd databases keyed by YouTube video id), Return YouTube Dislike, AniSkip (opening and ending times keyed by MyAnimeList id), and the AniList and MyAnimeList trackers. They are two HTTP calls each, so extensions with new capabilities and settings UI would be heavier than built-in clients. Each one tells a server something about what the user does.

## Decision
- Settings has a **Third-party integrations** page. Every integration is off by default, sends nothing while off, and has its own server URL, so a mirror or self-hosted instance works. The settings text states what each one sends.
- An item counts as a YouTube video when its `url` is a YouTube watch, shorts, live or `youtu.be` URL; core never reads a source or extension id for this.
- **SponsorBlock** and **DeArrow** use the hash-prefix endpoints: only the first 4 hex characters of `sha256(videoId)` leave the device. SponsorBlock segments merge with those from extensions declaring `segments`; the per-category action (skip, ask, ignore) and colour apply to both. DeArrow replaces titles and thumbnails in lists and the player only for locked submissions or those with votes >= 0.
- **Return YouTube Dislike** calls `GET <server>/votes?videoId=<id>` (default `https://returnyoutubedislikeapi.com`) only for the item open in the player. It has no hash-prefix endpoint, so it is the one integration that sends the full id, and the page says so. It is read-only, shows an estimate next to Dislike, and any failure means no count.
- **AniSkip** (`https://api.aniskip.com`, read-only) calls `GET {server}/v2/skip-times/{malId}/{episode}` only for a video entry numbered 1 or more, with types `op`, `ed`, `mixed-op`, `mixed-ed`, `recap`. The MAL id comes from the work's MyAnimeList tracker link, then a media link member (`mal:<id>` or a MyAnimeList URL), then the work's AniList link resolved through AniList's `idMal` (not stored, since a stored MAL link would be pushed to the tracker). No id means no request. `op`/`mixed-op` map to INTRO, `ed`/`mixed-ed` to OUTRO, and `recap` to `SegmentCategory.RECAP` (never sent to SponsorBlock).
- **AniList and MyAnimeList** are write-only trackers. Client ids come from build config (`anilist.clientId.desktop|android`, `mal.clientId.desktop|android`); a blank id hides that service on that platform. No client secret is used. AniList uses the implicit grant (token in the redirect fragment, `state` echoed and checked) with GraphQL `SaveMediaListEntry` and `scoreRaw` 0-100; MyAnimeList uses authorization code with PKCE `plain` and a refresh token, with `PATCH /anime|manga/{id}/my_list_status`, score 0-10. Redirects are `http://localhost:47615/callback` on desktop and `tyba://anilist-auth` or `tyba://mal-auth` on Android. Status maps CURRENT, PLANNED, COMPLETED, PAUSED, DROPPED and REPEATING to each service's equivalents. Tokens are device-only prefs, never backed up or synced.
- **YouTube Piped.** The `youtube` extension (in `tyba-extensions`) extracts locally by default, calling only `youtube.com` through the ANDROID_VR player client. It sets `userDomains: true`; a Piped API host the user adds is their opt-in to route through it, tried in order with local extraction as the fallback. Ids stay bare YouTube ids. Through Piped the instance sees what the user watches; locally, YouTube does. This is extension code, not app code.
- The push sends status, score, progress, rewatch count and dates per confirmed link; nothing a tracker holds is read back except the user's display name. Linking is a confirmed search: the user taps Link, edits the prefilled title and picks a result. On first push of a work, the Mihon tracker record fills what tyba lacks and progress never goes below it. Only a 401 or "Invalid token" signs the user out; a refused work is skipped and retried on the next change; 429, 5xx and network errors stop the pass for a backoff retry.

## Alternatives
- **One extension per service:** needs a new capability and per-extension settings UI for two calls.
- **Always-on with an opt-out:** tells servers what the user watches before they chose.
- **Two-way tracker sync:** reading back lists leaves no clear owner of conflicting data.

## Consequences
- Core holds YouTube URL parsing and small JSON clients; a server API change is an app release, not an extension update.
- Turning an integration on tells its server what the user browses or watches, by hash prefix where one exists.
- AniSkip ships without a published data licence; read-only use, off by default and a changeable server make that acceptable.
- A build without client ids has no tracker login.
