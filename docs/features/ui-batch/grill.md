# Grill: ui-batch (#426)

Features: #387, #390, #393, #419. Each implementer ends its last commit with `Closes #<n>`.

## Decisions

1. **#390 romanized tags** (`ja-ro`, `ko-ro`, `zh-ro`, any `*-ro`): the base language's flag with a small "R" badge, so they differ from the base tag.
2. **#390 languages without a country** (`la`, `eo`, ...): a neutral badge with the code's letters. Multi-country languages (ar, en, es) keep today's flag. No MangaDex language may render without a flag or badge; take the list from the MangaDex API docs.
3. **#393 intro/outro skip category**: not created in this batch; #394 adds it when AniSkip lands. No empty category.
4. **#393 groups**: section headers Watching, Reading, Library, Third-party integrations, Devices, App (M3 list headers). The planner places each of today's 15 categories. Trackers (AniList, MyAnimeList) and YouTube extras (SponsorBlock, DeArrow, Return YouTube Dislike) become two separate categories under Third-party integrations. Settings search and deep links still find and open every row.
5. **#419 origin format**: `Manifest.origin` is optional `{ "name": String, "url": String? }`. The app shows "From {name}" (only "From" is localized), linking to `url` when present, unlinked otherwise. No `origin` (native Tyba extension) means no badge. The app never interprets `kind`; extra keys the generator already emits (`kind`, `repo`, `commit`, `path`, `theme`, `upstreamName`) are ignored by the lenient JSON. Show the badge on the extension's page and in the repo browser.
6. **#419 generator**: tyba-extensions' generator emitting `name`/`url` is out of this batch (separate issue in tyba-extensions).
7. **#387 split pane**: a work with one volume/season uses the same list-detail layout as one with several (shelf left, chapters right on wide windows). No volume/season data keeps today's plain list. Amend ADR 0080 / 0093 where they state the "more than one" rule.

## Assumptions

- Strings go through the app's existing localization resources for every locale the app ships (English text as placeholder where no translation exists, following repo practice).
