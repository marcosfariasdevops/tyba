# Grill: ui-batch (#426)

Features: #387, #390, #393, #419. Each implementer ends its last commit with `Closes #<n>`.

## Decisions

1. **#390 romanized tags** (`ja-ro`, `ko-ro`, `zh-ro`, any `*-ro`): the base language's flag with a small "R" badge, so they differ from the base tag.
2. **#390 languages without a country** (`la`, `eo`, ...): a neutral badge with the code's letters. Multi-country languages (ar, en, es) keep today's flag. No MangaDex language may render without a flag or badge; take the list from the MangaDex API docs.
3. **#393 intro/outro skip category**: not created in this batch; #394 adds it when AniSkip lands. No empty category.
4. **#393 groups**: section headers Watching, Reading, Library, Third-party integrations, Devices, App (M3 list headers). The planner places each of today's 15 categories. Trackers (AniList, MyAnimeList) and YouTube extras (SponsorBlock, DeArrow, Return YouTube Dislike) become two separate categories under Third-party integrations. Settings search and deep links still find and open every row.
5. **#419 origin format**: `Manifest.origin` is optional `{ "name": String, "url": String? }`. The app shows "From {name}" (only "From" is localized), linking to `url` when present, unlinked otherwise. No `origin` (native Tyba extension) means no badge. The app never interprets `kind`; extra keys the generator already emits (`kind`, `repo`, `commit`, `path`, `theme`, `upstreamName`) are ignored by the lenient JSON. Show the badge on the extension's page and in the repo browser.
6. **#419 generator**: tyba-extensions' generator emitting `name`/`url` is out of this batch (separate issue in tyba-extensions).
7. **#387 never a plain list** (supersedes the first answer; the user decided this after seeing the volume code):
   - Every work with chapters or episodes shows the volume/season shelf, even with one volume, one block, or while the source walk is still running. The plain list goes away. A work with no chapters at all keeps today's empty state.
   - Wide windows use the same list-detail layout (shelf left, chapters right) for one volume as for several.
   - The global "per group" setting (today `VolumeBlockPref`/`EpisodeBlockPref`, free 5..100) becomes a choice of presets plus "Custom" (keeps a free number 5..100). Episode presets: 12, 13, 24, 26; chapter presets: 10, 15, 20. Defaults: 12 for episodes, 10 for chapters.
   - Per work: an "Organize in..." menu on the work's page overrides the preset for that work only (synced across devices like own volumes, ADR 0088), and links to the existing "Edit volumes".
   - Source volumes/seasons still win when the source sends them; presets apply only to works without them. The per-work option can also force preset blocks over the source's volumes.
   - Amend ADRs 0080, 0088, 0103 with a new ADR stating these rules.

## Assumptions

- Strings go through the app's existing localization resources for every locale the app ships (English text as placeholder where no translation exists, following repo practice).
