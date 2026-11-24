# 0075: Content languages and age ratings

Status: accepted, 2026-11-24. Issue #154. Extends [0002](0002-extension-format.md) (API 1.28.0), [0041](0041-content-language.md) and [0069](0069-image-sources-and-the-reader.md).

## Context
Image sources such as MangaDex publish one work in many languages. Each chapter is one translation, often from several scanlation groups, so chapter 12 can come five times. The API had no language on an item, so all of them would show mixed together. `contentLanguage` (0041) only asks a source to translate titles. The same sources rate their works by age (safe, suggestive, erotica, pornographic), and some sources are adult as a whole. The API had nothing for that either, and the app showed everything it was given.

## Decision
- **Items and series say what they are.** `Item.language` is a BCP 47 tag for the item's text or audio; for a translated chapter, it is the tag of the translation. `Item.group` names who released this version (a scanlation or fansub group). `Series.languages` lists the languages its entries come in. `Item.contentRating` and `Series.contentRating` take `safe`, `suggestive`, `erotica` or `pornographic`, the four levels most catalogues use. A rating this host does not know reads as `pornographic`, so a new level never slips past the user's limit.
- **Sources say what they cover.** `Manifest.languages` and `Manifest.nsfw`, overridden per source by `SourceSpec.languages` and `SourceSpec.nsfw`.
- **Two settings, synced:**
  - *Language › Reading languages* (`content.readingLanguages`): an ordered list. When nothing is picked, it is the app's language, then English.
  - *Distractions › Show content up to* (`content.maxRating`): Suggestive by default.
- **Extensions get both as globals.** `readingLanguages` is an array of tags in the user's order. `contentRatings` is an array of the ratings allowed, least adult first. An extension passes them to the source (MangaDex takes `translatedLanguage[]` and `contentRating[]`). Like `contentLanguage`, they are read when a runtime opens, so a change applies to the next call.
- **The host filters as well,** since an extension may ignore the globals. In every list a call returns, it drops items rated above the limit. It also drops entries of a series (items with `entry`) whose `language` the user does not read. A pick without a region covers its regions: `pt` covers `pt-BR`. An unrated item counts as `safe`, or as `erotica` in an adult source. A single object that was asked for (a detail, a series) is not dropped, because the user opened it.
- **Adult sources are listed only from Erotica up.** That covers Browse, search scopes and source pickers. Settings › Extensions still lists them, so they can be removed.
- **No `minApi` bump.** An older host ignores the new fields. An extension checks `typeof readingLanguages !== "undefined"`.

## Alternatives
- **One source per language,** as Mihon does. It means a dozen copies of one extension in Browse and search, and a work followed in one language cannot switch to another.
- **A per-work language picker only.** It is still wanted (see Consequences), but without a global list every work starts out in every language.
- **Blur instead of hide.** Covers would still be fetched and the titles shown, which is what someone who sets a limit wants to avoid.

## Consequences
- A lower limit or a new language applies to what loads next. Feed items and history already stored keep showing until a refresh, as with 0041; the setting's hint says so.
- Duplicate chapters from several groups still show side by side, each with its `group`. Choosing one group per work, and a language per work that overrides the list, are left to the reader's follow-up (0069 handoff).
- `sdk/tyba.d.ts` in `tyba-extensions` gains the TS lines in 0002 § 1.28.0.
