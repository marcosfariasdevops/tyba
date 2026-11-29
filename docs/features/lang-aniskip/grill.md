# Grill: lang-aniskip (umbrella #428)

Features: #389 reading-language order, #400 per-source title language, #394 AniSkip. Issue bodies: `tea issues <n>`. All answers below were accepted by the user as recommended.

## #389 Reading-language order

- Q1 Per-work order: reuse `workLanguagesPref(source, id)` (already a list of tags); list order is the priority. No new pref, no migration.
- Q2 Dialog: checked languages on top in their order, with a drag handle plus move up/down buttons (keyboard, a11y); unchecked below, outside the order; checking one appends it to the end of the order. Bounded height, scrolls (40+ languages). "Use default" clears the per-work pick as today.
- Global order: Settings > Language > Reading languages becomes reorderable the same way; first = default.
- Q3 Until #388 lands (later wave), translation rows within a chapter follow the effective order (first language on top).
- ADR 0089 amended (order, not only a set).

## #400 Title language per source

- Q4 Only the title language per source; no per-source reading-languages override (per-work covers it).
- Q5 The app only passes `contentLanguage` (including romanized tags such as `ja-ro` as a selectable choice). Picking English/romaji alternative titles is the MangaDex extension's job in tyba-extensions (ADR 0003: no source code here); a follow-up issue there if needed.
- Q6 A "Titles language" row on the extension page: Use default (global `content.titlesLanguage`), Original, or a language. Stored per source id, `PrefScope.SYNCED`. The runtime for that source gets the override as `contentLanguage` (`Repos.kt:107`).
- ADR 0041 amended (global default plus per-source override).

## #394 AniSkip

- Facts: API code is MIT (github.com/aniskip/aniskip-api); no published data licence, terms, rate limits or attribution requirement; the org ships its own third-party client (aniskip-jellyfin). Endpoint: `GET /v2/skip-times/{malId}/{episodeNumber}?types=op&types=ed&types=mixed-op&types=mixed-ed&types=recap&episodeLength=<seconds>`; response `{found, results:[{interval:{startTime,endTime}, skipType, skipId, episodeLength}]}`.
- Q7 MAL id from: (a) a MyAnimeList tracker link, (b) an AniList tracker link via AniList's `idMal` (one request, only when AniSkip is on), (c) a work media link pointing at myanimelist.net. No id: no lookup.
- Q8 Mapping into existing segment categories: op and mixed-op -> intro, ed and mixed-ed -> outro, recap -> recap; create a category only if one is missing. Per-category Skip/Ask/Ignore and seek-bar colours apply.
- Q9 Read only (no submit, no vote). Off by default; server field defaulting to `https://api.aniskip.com`. Own category under Third-party integrations (#393 merged). Privacy note like the other integrations; no request while disabled.
- Q10 Kept in the batch. New ADR records the licence facts above and the read-only, opt-in, configurable-server decision.
