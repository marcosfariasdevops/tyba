# 0002: Sources are sandboxed TypeScript/JS extensions

Status: accepted, 2026-11-17.

## Context
Sources live outside the app (as in Mihon), so the app ships no scraping code. Mihon's format is Android APKs loaded via a classloader, which can't run in a Flatpak or be sandboxed. YouTube extraction also needs to run the site's player JS, so a JS engine is needed anyway. No compatibility with other apps' plugins is required.

## Decision
- An extension is one bundled `.js` file plus `manifest.json`:
  - `id`, `name`, `version`, `minApi`
  - `domains`: the allowlist
  - `capabilities`: search, feed, creator, detail, streams, live
- Extensions are written in TypeScript against a typed SDK published to npm (Apache-2.0). The SDK is generated from `:extension-api`.
- They run in QuickJS (quickjs-kt). The host exposes only `http` (Ktor, limited to the manifest's `domains`), `html`, `json` and a per-extension store. Nothing else is reachable.
- The API is versioned with semver. The app refuses an extension whose `minApi` is newer than the app's API. Changes within a major version are additive only. Only a major version bump drops old extensions.
- Podcasts over RSS/OPML are native, not an extension: RSS is an open standard.

## Alternatives
- **Compiled Kotlin (dex + jar).** It's the most powerful, but has no sandbox, so the domain allowlist would only be advisory.
- **WASM.** Sandboxed and works with any language, but the authoring toolchain is heavy and the host still has to provide HTML parsing.

## Consequences
- One artifact runs on both platforms, and updates are a download, not an app release.
- JS is slower than native code. That's fine for scraping, but hot paths such as HTML parsing must be host functions.

## Bundle contract (v1.0.0, implemented in `:core` `ExtensionRuntime`)
- The bundle is a script, not a module. It sets `globalThis.extension` to an object with any of `search(query, cursor)`, `feed(cursor)`, `creator(id)`, `uploads(creatorId, cursor)`, `detail(id)`, `streams(id)`. Each may be async and returns plain JSON matching the `:extension-api` models.
- Globals: `http.fetch(url, {method, headers, body})` and `http.get(url, {headers})` resolve to `{url, status, headers, body}`. Redirects are followed by the host, and each hop is checked against `domains`. `html.select(source, css)` returns `[{text, html, attrs}]`. `store.get(key)` and `store.set(key, value)` take strings. JSON is the JS built-in.
- `grants.domains` lists the hosts the user granted ([ADR 0005](0005-user-granted-domains.md)).
- Limits: 64 MB of memory. Response bodies are text.

## API 1.1.0 (additive)
- Capability `segments` and manifest field `segmentSources` (source ids it covers; required when `segments` is declared).
- The bundle may implement `segments(source, itemId, url)` returning `[{startSeconds, endSeconds, category}]`, category one of sponsor, intro, outro, selfpromo, interaction, preview, filler.
- 1.0.0 extensions still load (minor bump).

## API 1.2.0 (additive)
- `Item.membersOnly` (default false): the item needs a membership to play.
- `Creator.tabs`: the tabs the creator has content in, in display order (videos, shorts, live, playlists, community). Empty (1.0/1.1 extensions) means Videos only, from `uploads`. No new capability.
- The bundle may implement, each returning a `Page` and taking an optional cursor: `tabItems(creatorId, tab, cursor)` -> `Page<Item>` (`tab` is `"shorts"` or `"live"`; Videos stays `uploads`), `playlists(creatorId, cursor)` -> `Page<PlaylistRef>`, `playlist(playlistId, cursor)` -> `Page<Item>`, `posts(creatorId, cursor)` -> `Page<Post>`. An extension lists a tab only when it implements the function and the creator has content there.
- `PlaylistRef`: `id`, `title`, `url`, `thumbnail?`, `itemCount?`, `creator?`.
- `Post`: read-only community post: `id`, `url`, `creator?`, `text`, `publishedAtMillis?`, `images`, `likes?`, `comments?`, `video?` (an `Item`), `poll?`, `membersOnly`.
- `Poll`: `choices`, `totalVotes?`. `PollChoice`: `text`, `votePercent?` (0..100, null when hidden), `image?`.
- 1.0.0 and 1.1.0 extensions still load.

## API 1.3.0 (additive)
- `Manifest.icon` (optional): a `data:image/png;base64,` URI, square, at most 64 KiB decoded, 64x64 or larger recommended. It is covered by the signature because it is in the manifest. The host never fetches an icon, and ignores an invalid one and shows a letter avatar.
- `Detail.related`: items suggested next, in the source's order, shown as "Up next" in the player. Tap to play, no autoplay. Empty when the source has none.
- 1.0.0, 1.1.0 and 1.2.0 extensions still load. An extension needs `minApi` 1.3.0 only if it relies on the host reading these fields.

## API 1.6.0 (additive)
- `Detail.category` (optional): the source's own category name for the item, as the source writes it (YouTube: "Gaming", "Music"...). The host can group subscriptions by it (opt-in setting).
- Older extensions still load; the host treats a missing category as none.

## API 1.7.0 (additive)
- `ContentType` gains `music`: a song or album track. The host draws it as a record with the cover as its label, and the feed and groups can filter on it.
- A type the host does not know reads as `video`, so a later type never fails a page on an older host. An extension that sends `music` needs `minApi` 1.7.0: a 1.6 host cannot read the type, and the minApi gate keeps the extension off it.
- Older extensions still load.

## API 1.8.0 (additive)
- `Manifest.idSpace` (optional): extensions that share item ids (YouTube and YouTube Music both use bare YouTube ids) set the same value. Search then shows one result per (idSpace, id): the first source to list it keeps its place, and a more specific type (`music`) from another source replaces a plain `video`.
- Without it an extension's ids are its own, as before. Older hosts ignore the field, so it needs no `minApi` bump.

## API 1.9.0 (additive)
- Capability `chat`. The bundle may implement `chat(id)` -> `{url, send}` and `chatParse(frames)` -> `{messages, reply}`; a message is `{id, author, color?, badges, parts, timeMillis}`, a part is `{text}` or `{emote}`.
- `chat(id)` may return `{unavailable: "<reason>"}` instead of a URL (`interface ChatEndpoint { url?: string; send?: string[]; unavailable?: string }`): the host opens no socket and the Chat tab shows the reason.
- Details and gating in [ADR 0010](0010-live-chat.md).
- An extension that declares `chat` needs `minApi` 1.9.0; older extensions still load.

## API 1.10.0 (additive)
- Optional `resolvePlaylist(url)` -> `PlaylistRef | null`: the playlist a pasted link (or bare id) names, or null when the link is not this source's. Its `id` is what `playlist(id, cursor)` takes.
- The host imports it as a synced playlist: read-only, re-fetched page by page every 6 hours and when opened. No capability and no `minApi` bump: the host checks that the function exists.

## API 1.11.0 (additive)
- `Manifest.settings` (optional): `[{key, type}]`, settings the user picks on the extension's page. `key` is `[a-z][a-zA-Z0-9]{0,31}`, unique. A host skips a `type` it does not know.
- Type `region`: an ISO 3166-1 alpha-2 code, or unset for "automatic" (the extension works out the country from the user's connection, as the source sees it).
- Global `settings.get(key)` returns the user's pick or null. An extension that also runs on older hosts checks `typeof settings !== "undefined"`; then it needs no `minApi` bump.
- The host paces every extension's requests per host, outside the API: automatic by default (a 429 or 503 doubles the gap between calls and is retried when `Retry-After` asks for 10 s or less; ten successes in a row shrink the gap by a quarter), or a fixed rate per minute, or none. The pick is per device.

## API 1.12.0 (additive)
- `Manifest.strings` (optional): `{"<language tag>": {"<English text>": "<translation>"}}`. The bundle keeps returning English; the host shows the translation for the app's language (exact tag, else the same language, e.g. pt-PT reads pt-BR), else the text as is. It covers feed section titles, categories (before the host's own category names) and setting labels. What the host stores stays English, so a new language never splits groups or filters.
- `SettingSpec` gains `title`, `hint`, `options` (`[{value, title}]`) and `default`. New types: `choice` (one of `options`; needs `title` and `options`, `default` must be one of them) and `toggle` (`"true"` or `"false"`; needs `title`). An unset setting reads its `default`.
- An extension that relies on these needs no `minApi` bump: an older host ignores the fields and shows English, or no row for a type it does not know.

## API 1.13.0 (additive)
- `Stream.label` and `Stream.original` (optional, for `audio-only` streams): the source's name for the audio track ("English (original)", "Portuguese (dubbed)") and which track is the original. The host shows the label in its audio-language picker and treats the original as the fallback when no track matches the user's language; without `original` the first listed track stays the original.
- `Subtitle.translateUrl` and `Streams.translations` (optional): a captions track the source can machine-translate, `{lang}` standing for one of `translations`' tags. The host offers those languages under Auto-translate and loads the result as one more side-loaded track.
- No `minApi` bump: an older host ignores the fields.

## API 1.14.0 (additive)
- `Manifest.sources` (optional): `[{id, name, icon?, capabilities?}]`, several sources of one extension, each its own entry in Browse, search and filters; installed, signed and configured once. `id` is `[a-z][a-z0-9-]{0,31}`, unique; `capabilities` is a subset of the manifest's (empty: all). Item and creator ids stay unique per extension.
- With `sources`, the host appends the source id as one extra, last argument to **every** call, after all the call's own arguments (optional ones are passed as `null`): `search(query, cursor, source)`, `feeds(source)`, `feed(cursor, section, source)`, `creator(id, source)`, `uploads(creatorId, cursor, source)`, `tabItems(creatorId, tab, cursor, source)`, `playlists(creatorId, cursor, source)`, `playlist(playlistId, cursor, source)`, `resolvePlaylist(url, source)`, `posts(creatorId, cursor, source)`, `detail(id, source)`, `streams(id, source)`, `segments(contentSource, itemId, url, source)`, `chat(id, source)`, `chatParse(frames, source)`, `timedComments(id, fromSeconds, source)`. Without `sources` nothing is appended (unchanged).
- When the host has no source context (history, subscriptions, the library) it passes the first declared source. An extension must accept its ids under any of its sources. An older host ignores `sources` and appends nothing: an extension that treats a missing source as its first one needs no `minApi` bump for `sources`.
- `Detail.parts` (`[{id, title, durationSeconds?, thumbnail?}]`) and `Detail.partsKind` (`parts` | `episodes`): non-empty `parts` make the host play `streams(part.id)`, never `streams(item.id)`. An older host ignores them (it plays `streams(item.id)`, so a parts item should still return its first part there).
- `Subtitle.format` (`vtt`, `srt`, `ass`, `ttml`, `bcc` or another name): see [ADR 0012](0012-subtitle-conversion.md).
- `ChatEndpoint.binary`: every received frame reaches `chatParse` base64-encoded, and every `send`/`reply` entry is base64 sent as a binary frame ([ADR 0010](0010-live-chat.md)).
- Capability `timed-comments` and `timedComments(id, fromSeconds)` -> `{comments, untilSeconds}`: comments with `atSeconds` in `[fromSeconds, untilSeconds)`, `untilSeconds` null meaning to the end ([ADR 0011](0011-timed-comments.md)). An older host cannot decode the capability, so it needs `minApi` 1.14.0; `parts`, `format`, `binary` and `binary` HTTP need no bump.
- HTTP: `http.fetch(url, {binary: true})` (and `http.get`) resolves with `body` as base64 of the raw bytes (protobuf, deflate). Without it bodies stay text.
- TS block (for `sdk/tyba.d.ts`):
```ts
interface SourceSpec { id: string; name: string; icon?: string | null; capabilities?: string[] } // manifest.json "sources"
type PartsKind = "parts" | "episodes";
interface Part { id: string; title: string; durationSeconds?: number | null; thumbnail?: string | null }
// Detail gains: parts?: Part[]; partsKind?: PartsKind
// Subtitle gains: format?: "vtt" | "srt" | "ass" | "ttml" | "bcc" | string | null
// ChatEndpoint gains: binary?: boolean
type CommentPosition = "scroll" | "top" | "bottom";
interface TimedComment { id: string; text: string; atSeconds: number; color?: string | null; author?: string | null; position?: CommentPosition }
interface TimedComments { comments?: TimedComment[]; untilSeconds?: number | null }
// Extension gains: timedComments?(id: string, fromSeconds: number, source?: string): Promise<TimedComments>;
// every call gains a trailing `source?: string` (see the list above); HttpOptions gains binary?: boolean
```

## API 1.15.0 (additive)
- `PlaylistRef.thumbnails` (optional, up to the first 3 item thumbnails in playlist order) lets the host draw the playlist mosaic without fetching the playlist; without it the host fetches the first page of each visible playlist once per session. No `minApi` bump: an older host ignores the field.
- TS line (for `sdk/tyba.d.ts`):
```ts
// PlaylistRef gains: thumbnails?: string[]
```

## API 1.16.0 (additive)
- `SizedImage { url, width?, height? }` and three optional lists: `Item.thumbnails`, `CreatorRef.avatars`, `Creator.avatars` and `Creator.banners`. The host picks one size per image kind by the user's Low / Medium / High / Original choice in Settings > Appearance: the width nearest to the kind's target (ties to the larger); Original = the widest. The single URL (`thumbnail`, `avatar`, `banner`) stays the fallback when the list is empty, and what older hosts use. No `minApi` bump: an older host ignores the lists, and the host decodes leniently.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// new: interface SizedImage { url: string; width?: number; height?: number }
// Item gains: thumbnails?: SizedImage[]; CreatorRef gains: avatars?: SizedImage[]; Creator gains: avatars?: SizedImage[]; banners?: SizedImage[]
```

## API 1.17.0 (additive)
- Optional `resolveUrl(url)` -> `UrlTarget | null` (`{kind: item | creator | playlist, id, timeSeconds?}`): what a link names, or null when it is not this source's. Details, the tie-break and the host's timeout in [ADR 0016](0016-url-claiming.md). No capability and no `minApi` bump: the host checks that the function exists.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// new: type UrlKind = "item" | "creator" | "playlist"; interface UrlTarget { kind: UrlKind; id: string; timeSeconds?: number | null }
// Extension gains: resolveUrl?(url: string, source?: string): Promise<UrlTarget | null>
```

## API 1.18.0 (additive)
- Optional `comments(id, cursor)` -> `Page<Comment>`: the comments below the video, the source's default order; a `Comment.repliesCursor` passed as `cursor` pages that comment's replies. Details in [ADR 0018](0018-comments.md). No capability and no `minApi` bump: the host checks that the function exists.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// new: interface Comment { id: string; text: string; author?: CreatorRef | null; publishedAtMillis?: number | null; likes?: number | null; replies?: number | null; repliesCursor?: string | null; pinned?: boolean; byCreator?: boolean; hearted?: boolean }
// Extension gains: comments?(id: string, cursor: string | null, source?: string): Promise<Page<Comment>>
```

## API 1.19.0 (additive)
- `Item.short` (default false): a short-form vertical video, like a YouTube Short. The host hides these when the user turns on Hide Shorts ([ADR 0022](0022-distractions.md)). No capability and no `minApi` bump.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// Item gains: short?: boolean
```

## API 1.20.0 (additive)
- Optional `suggestions(query)` -> `string[]`: what the source would complete the typed text to, best first. The host asks only while Settings › Privacy & security › Search suggestions from sources is on, after a short pause in typing and for at least two characters, waits at most 3 s, and shows at most 8 across sources; a failure shows nothing. No capability and no `minApi` bump: the host checks that the function exists.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// Extension gains: suggestions?(query: string, source?: string): Promise<string[]>
```

## API 1.21.0 (additive)
- `Manifest.commentSorts` (and `SourceSpec.commentSorts`, which overrides it for that source): the orders the extension's `comments` accepts, as `"top"` and `"newest"`, the default first. Empty or absent: the source's own order only, and the host shows no switch. A manifest that lists orders needs `minApi` 1.21.0; ids the host does not know are ignored.
- `comments(id, cursor, sort, source?)`: when the manifest lists orders the host passes the chosen one as the third argument (null for the default), before `source`; an extension that lists none still gets `comments(id, cursor, source?)` unchanged. A cursor belongs to the order it came from: changing the order starts again at the first page. Details in [ADR 0018](0018-comments.md).
- TS lines (for `sdk/tyba.d.ts`):
```ts
// new: type CommentSort = "top" | "newest"
// Manifest gains: commentSorts?: CommentSort[]; SourceSpec gains: commentSorts?: CommentSort[]
// Extension.comments becomes: comments?(id: string, cursor: string | null, sort?: CommentSort | null, source?: string): Promise<Page<Comment>>  // sort is passed only when the manifest lists commentSorts
```

## API 1.22.0 (additive)
- `Creator.tags` (default empty): the source's own tags or keywords for the channel, as it shows them. The host keeps them with the channel's cached header and lets group rules match on them ([ADR 0033](0033-group-rules.md)). No capability and no `minApi` bump.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// Creator gains: tags?: string[]
```

## API 1.23.0 (additive)
- Global `contentLanguage`: `"original"` or a BCP 47 tag, the language the user wants titles and descriptions in (Settings › Language › Titles and descriptions; the app language by default). A source that translates its text asks for this language; for `"original"` it returns the text as the creator wrote it. Details in [ADR 0041](0041-content-language.md).
- No capability and no `minApi` bump: an extension that checks `typeof contentLanguage !== "undefined"` runs on older hosts.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// API 1.23.0: "original" or a BCP 47 tag; undefined on older hosts
const contentLanguage: string;
```

## API 1.24.0 (additive)
- `Item.kind` (`"media"` default, `"series"`): a series card; its `id` is what `series(id)` takes. An unknown kind reads as media.
- `Item.episode` (`EpisodeRef`: `seriesId`, `seriesTitle`, `seasonId?`, `season?`, `number?`): the item is one episode of a series. `number` is a decimal for specials such as 12.5.
- Optional `series(id)` -> `Series` (`id`, `title`, `url`, `poster?`, `banner?`, `description?`, `genres`, `year?`, `ongoing?`, `creator?`, `type`, `seasons`), and `season(seriesId, seasonId, cursor)` -> `Page<Item>`, the episodes in play order. `Season`: `id`, `title`, `number?`, `episodeCount?`, `thumbnail?`.
- `UrlKind.SERIES`: `resolveUrl` names a series; `id` goes to `series`.
- No capability and no `minApi` bump: the host checks that `series` exists. Details in [ADR 0066](0066-series-and-seasons.md).
- TS lines (for `sdk/tyba.d.ts`):
```ts
// new: type ItemKind = "media" | "series"
// new: interface EpisodeRef { seriesId: string; seriesTitle: string; seasonId?: string | null; season?: number | null; number?: number | null }
// new: interface Season { id: string; title: string; number?: number | null; episodeCount?: number | null; thumbnail?: string | null }
// new: interface Series { id: string; title: string; url: string; poster?: string | null; banner?: string | null; description?: string | null; genres?: string[]; year?: number | null; ongoing?: boolean | null; creator?: CreatorRef | null; type?: ContentType; seasons: Season[] }
// Item gains: kind?: ItemKind; episode?: EpisodeRef | null
// UrlKind gains: "series"
// Extension gains: series?(id: string, source?: string): Promise<Series>; season?(seriesId: string, seasonId: string, cursor: string | null, source?: string): Promise<Page<Item>>
```

## API 1.25.0 (additive)
- Generic series names ([ADR 0068](0068-series-in-generic-terms.md)): `Season` -> `Section` (`Series.sections`), `season(seriesId, seasonId, cursor)` -> `section(seriesId, sectionId, cursor)`, `EpisodeRef` -> `EntryRef` (`sectionId`, `section`), `Item.episode` -> `Item.entry`. `Section.episodeCount` -> `entryCount`. The host still reads the 1.24.0 keys and a bundle exporting `season`.
- `Series.sectionLabel?` (`"season" | "volume" | "arc" | "part"`) and `Series.entryLabel?` (`"episode" | "chapter" | "issue" | "track"`); missing or unknown: the content type's default.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// renamed: interface Season -> interface Section { id: string; title: string; number?: number | null; entryCount?: number | null; thumbnail?: string | null }
// renamed: interface EpisodeRef -> interface EntryRef { seriesId: string; seriesTitle: string; sectionId?: string | null; section?: number | null; number?: number | null }
// Series: seasons -> sections: Section[]; gains sectionLabel?: "season" | "volume" | "arc" | "part"; entryLabel?: "episode" | "chapter" | "issue" | "track"
// Item: episode -> entry?: EntryRef | null
// Extension: season? -> section?(seriesId: string, sectionId: string, cursor: string | null, source?: string): Promise<Page<Item>>
```

## API 1.26.0 (additive)
- `ContentType` gains `"comic"`: works made of page images ([ADR 0069](0069-image-sources-and-the-reader.md)).
- Optional `pages(itemId)` -> `Pages` (`images`: `PageImage[]` in reading order, `headers` sent with every image request of the chapter). `PageImage`: `url`, `width?`, `height?`. The host checks that `pages` exists.
- `Series.readingMode?` (`"vertical" | "paged-ltr" | "paged-rtl"`): the reader's first mode for the work.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// ContentType gains: "comic"
// new: interface PageImage { url: string; width?: number | null; height?: number | null }
// new: interface Pages { images: PageImage[]; headers?: Record<string, string> }
// Series gains: readingMode?: "vertical" | "paged-ltr" | "paged-rtl"
// Extension gains: pages?(itemId: string, source?: string): Promise<Pages>
```

## API 1.27.0 (additive)
- `Creator.externalIds?` and `Series.externalIds?`: the channel's or work's ids in other catalogues, scheme to id ([ADR 0072](0072-media-graph-service.md)). Known schemes: `youtube`, `twitch`, `mal`, `anilist`, `tmdb`, `tvdb`, `imdb`, `mangaupdates`, `isbn`, `wikidata`.
- The host normalizes what an extension returns: schemes trimmed and lowercased, ids trimmed; a blank scheme or id, or a scheme that is not `[a-z0-9-]+`, is dropped. Missing: no ids.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// Creator gains: externalIds?: Record<string, string>
// Series gains: externalIds?: Record<string, string>
```

## API 1.28.0 (additive)
- `Item.language?` (BCP 47), `Item.group?` (who released this version: a scanlation or fansub group) and `Item.contentRating?`. `Series.languages` and `Series.contentRating?`. Ratings: `"safe" | "suggestive" | "erotica" | "pornographic"`; an unknown one reads as `pornographic`.
- `Manifest.languages`, `Manifest.nsfw`; `SourceSpec.languages?` and `SourceSpec.nsfw?` override them (null: the manifest's).
- Globals `readingLanguages` (tags, the user's order) and `contentRatings` (allowed ratings, least adult first). The host also drops listed items above the user's rating and entries in languages they do not read. Details in [ADR 0075](0075-content-languages-and-age-ratings.md).
- TS lines (for `sdk/tyba.d.ts`):
```ts
// new: type ContentRating = "safe" | "suggestive" | "erotica" | "pornographic"
// Item gains: language?: string | null; group?: string | null; contentRating?: ContentRating | null
// Series gains: languages?: string[]; contentRating?: ContentRating | null
// Manifest gains: languages?: string[]; nsfw?: boolean
// SourceSpec gains: languages?: string[] | null; nsfw?: boolean | null
// new globals: declare const readingLanguages: readonly string[]; declare const contentRatings: readonly ContentRating[]
```

## API 1.29.0 (additive)
- `Item.stats?` (`ItemStats`: `views?`, `likes?`, `comments?`): the counts the source shows for the entry, e.g. a chapter's views on MangaDex. The host shows them on the series page; a null count is not shown.
- `Item.unavailable?`: why the source lists an entry it cannot open (a removed or licensed chapter), or an empty string when it gives no reason; null means it can open. The host keeps it listed, marks it and tells the reason when it is tapped, never opens it, and skips it when moving to the next or previous entry. A followed series' feed leaves it out.
- No capability and no `minApi` bump: an older host ignores both fields.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// new: interface ItemStats { views?: number | null; likes?: number | null; comments?: number | null }
// Item gains: stats?: ItemStats | null; unavailable?: string | null
```

## API 1.30.0 (additive)
- `Series.tags` (`Tag`: `id`, `name`): the source's genres and tags with the ids it lists works by. When given, the host shows them as chips instead of `genres` ([ADR 0082](0082-series-tags.md)).
- The bundle may implement `tagged(tagId, cursor)` -> `Page<Item>`: the works listed under the tag, a page at a time (series cards, `kind: "series"`). The host checks that it exists; without it a tag chip opens nothing.
- No capability and no `minApi` bump: an older host ignores both.
- TS lines (for `sdk/tyba.d.ts`):
```ts
// new: interface Tag { id: string; name: string }
// Series gains: tags?: Tag[]
// Extension gains: tagged?(tagId: string, cursor: string | null, source?: string): Promise<Page<Item>>
```
