# 0089: Per-work reading languages

Status: accepted, 2026-11-25. Issue #194. Extends [0075](0075-content-languages-and-age-ratings.md). Amended by [0115](0115-a-flag-or-badge-for-every-language.md): every country's flag, romanized and letter badges, flags in the app language and VPN lists. Amended by [0116](0116-reading-languages-are-ordered.md): the pick and the global list are ordered. Amended by [0119](0119-one-row-per-entry.md): one row per entry. Amended by [0140](0140-reader-next-and-previous-visit-one-release-per-entry.md): the reader's next and previous visit one release of each entry.

## Context
0075 left a per-work language as a follow-up. Reading languages are one global list, so a work published only in a language the user does not read showed no chapters at all, and a user who wants one series in Japanese had to change the setting for every work.

## Decision
- **A work can have its own pick.** The setting is `content.work.<source>.<seriesId>.languages` (`workLanguagesPref`), synced: comma-separated tags taken from the work's `Series.languages`. Empty follows Settings › Language › Reading languages.
- **The effective list** (`effectiveWorkLanguages`):
  - the pick, when it names tags the work lists (all of it when the work lists none);
  - else the tags of `Series.languages` that the global list covers (`languageCovers`), in the global list's order;
  - none covered: the work's first language, so a work never shows nothing because of a language;
  - a work that lists no languages and has no pick gets the global list.
  Tags compare case-insensitively and keep the work's own spelling (`pt-br` stays `pt-br`), because extensions pass them back to the source.
- **Every per-work call sends the list as `readingLanguages`, and the host filter applies the same list.** That covers the series page, the refresh of followed series, chapter downloads, the reader's next and previous chapter and media-link pages.
- **The global is read per call.** `readingLanguages` is a getter, and `ExtensionRuntime.series` and `section` take an optional override for one call. An extension that reads it inside a call sees the work's list. One that saved it at load time gets the global list, and the host still filters the result.
- **A picker on the series page,** hidden below 2 languages, with "Use default".
- **A changed pick drops the work's cached sections,** since they were filtered by the old list.
- **Flags are bundled vectors from country-flag-icons (MIT), not emoji,** because Windows has no flag emoji. They are its 3:2 SVGs converted to Android vector XML, which Compose resources draw on every platform (plain SVG resources do not load on Android). country-flag-icons, not flag-icons, because its flags are drawn for small sizes: flat paths, no `<use>`, clip paths or gradients, which the converter drops. Language to country for a tag without a region: en US, pt BR, pt-PT PT, es ES, es-419 and es-LA MX, zh, zh-CN and zh-Hans CN, zh-HK HK, zh-TW and zh-Hant TW, ja JP, ko KR, fr FR, de DE, it IT, ru RU, ar SA, hi IN, id ID, nl NL, pl PL, sv SE, th TH, tr TR, uk UA, vi VN. A tag's own region wins, and an unknown tag gets a generic language icon. Flags show in the picker, the chapter row and Settings, with the name next to the flag.
- **Duplicate chapters from several groups stay side by side,** each with its flag and group.

## Alternatives
- **A column on `tracked`:** only tracked works could have a pick.
- **One runtime per work during refresh:** costs a QuickJS start per series.
- **Emoji flags:** missing on Windows.

## Consequences
- No API change and no `minApi` bump.
- tyba-extensions should read `readingLanguages` inside calls, not at load time.
- The pick syncs and travels in the Settings backup section.
- The override is one field on the runtime, so two calls at once on one runtime would see each other's list. Per-work calls run alone today.
- A work with no language in common with the global list now shows its first language instead of nothing.
- One chapter per number, chosen by language order, may come later.
