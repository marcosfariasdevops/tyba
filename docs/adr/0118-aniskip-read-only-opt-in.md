# 0118: AniSkip is a read-only, opt-in integration

Status: accepted, 2026-11-29. Extends [0007](0007-third-party-integrations.md). Issue #394.

## Context
[AniSkip](https://github.com/aniskip/aniskip-api) is a crowd-sourced database of opening, ending, mixed and recap times for anime episodes, keyed by MyAnimeList id and episode number. Its API code is MIT. It publishes no data licence, terms, rate limits or attribution requirement, and its maintainers ship their own third-party client (aniskip-jellyfin). It is not a content source and nothing is scraped.

## Decision
- AniSkip is built in beside SponsorBlock, with its own Third-party integrations category. It is off by default and its server (`https://api.aniskip.com`) is configurable, so a mirror or self-hosted instance works.
- Shipping without a published data licence is accepted because the integration is read only (nothing is submitted or voted), off until the user turns it on, and points at a server the user can change.
- No request leaves the device while the switch is off.
- The request is `GET {server}/v2/skip-times/{malId}/{episode}` with the types `op`, `ed`, `mixed-op`, `mixed-ed` and `recap` and the episode length. It is made only for a video entry whose number is a whole number of 1 or more, and a 404 or `found:false` means no data.
- The MyAnimeList id comes from, in order:
  1. the work's MyAnimeList tracker link;
  2. a media link containing the work, through a reference member `mal:<id>` or a member URL `https://myanimelist.net/anime/<id>`;
  3. the work's AniList tracker link, resolved through AniList `Media(id) { idMal }`.

  No id means no request. The id from AniList is not stored: a stored MyAnimeList link would be pushed to the tracker ([0097](0097-anilist-and-myanimelist-write-only-sync.md)).
- Categories: `op` and `mixed-op` are INTRO, `ed` and `mixed-ed` are OUTRO, and `recap` is a new `SegmentCategory.RECAP` (extension API 1.32.0). SponsorBlock has no recap category, so RECAP is not sent to it. The per-category actions and colours apply as for any other segment.
