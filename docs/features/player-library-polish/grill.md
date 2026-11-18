# Grill: player-library-polish

Repos: `~/Projects/tyba` (app) and `~/Projects/tyba-extensions` (extensions; source/scraping code lives only there, ADR 0003).

## Features

1. Back after opening a search result (channel, playlist, video) returns to main instead of the search.
2. YouTube instances (Piped) are managed outside the YouTube extension, in a separate "Instances" section of `ExtensionSettings.kt`.
3. Video thumbnails show the source name ("youtube"); show the source's icon instead.
4. Player right panel: tabs for chapters, up next (source suggestions) and the user queue.
5. A Disliked playlist like Liked, plus a Return YouTube Dislike integration.

## Decisions

- Q1 Instances: each installed extension gets its own settings page, opened by tapping its row. Its instance list (grants) moves there; the separate "Instances" section is removed. The page is the home for future per-extension settings.
- Q2 Icon: add an optional `icon` field to the extension manifest (extension-api minor bump); YouTube and PeerTube extensions ship one. The app shows it on thumbnails in place of the source name. No icon: fall back to today's letter avatar. No favicon fetching.
- Q3 Up next data: add `related: List<Item> = emptyList()` to `Detail` (extension-api minor bump). YouTube fills it from Piped `relatedStreams` and from local extraction where parseable; PeerTube may leave it empty.
- Q4 Up next behaviour: tap-to-play list only. No autoplay of suggestions.
- Q5 Tabs: the player side panel gets tabs Chapters / Up next / Queue. On narrow layouts the same tabs replace the chapter list and queue below the player. Tabs with no content are hidden. Default tab: Queue when non-empty, else Up next.
- Q6 Dislike: new builtin playlist `DISLIKED` ("Disliked"). Like and dislike are mutually exclusive: disliking removes from Liked and vice versa.
- Q7 Return YouTube Dislike: in Integrations, a switch plus server URL, default `https://returnyoutubedislikeapi.com`, off by default (like SponsorBlock/DeArrow in `core/src/commonMain/kotlin/integrations/Integrations.kt`). When on, the player shows the dislike count next to the dislike button, only for YouTube items (`youtubeVideoId`). Read-only: no voting.
- Q8 Back from search: every destination opened from search (channel, playlist, video) returns to the search with the same query, results and scroll position.

## Assumptions

- Extension-side work (manifest icons, `related` in the YouTube extension) is planned as a separate batch in `tyba-extensions` with the same slug, after the app-side API change is merged.
