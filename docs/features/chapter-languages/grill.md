# Grill: chapter languages with flags (#194)

Q1 Global filter: keep the existing ceiling (Distractions › Show content up to, ADR 0075)? **Yes.** No host change for it; the MangaDex extension (tyba-extensions, separate issue, outside this batch) honours `contentRatings` and rates its items.

Q2 MangaDex's own "Translated language" setting goes, replaced by global reading languages? **Yes** (extension repo, outside this batch).

Q3 Per-work picker: a language icon button in the series page top bar opens a menu of checkboxes, one per language in `Series.languages`, each with flag + name. Starts with the user's reading languages that the work has (if none overlap: the work's first language). A pick applies to that work only, is saved per work (synced, travels in backups like other per-series data), and "Use default" clears it. Generic: any source whose Series has languages (button hidden when it has fewer than 2). **Yes.**
  - The pick must reach the extension: when the host calls `section` (and other per-series calls) for that series, `readingLanguages` is the work's pick, and the host's ContentFilter uses the same list for that call.

Q4 Same chapter in several languages: show all side by side, each with a flag badge and its `group`. **Yes.** (One-per-number by language order is a possible later option.)

Q5 Flags: bundled vector flags from flag-icons (MIT; only the countries the map uses), not emoji (Windows has no flag emoji). Language→country map for tags without region: en→US, pt→BR, pt-PT→PT, es→ES, es-419/es-LA→MX, zh/zh-CN/zh-Hans→CN, zh-HK/zh-Hant/zh-TW→HK/TW, ja→JP, ko→KR, fr→FR, de→DE, it→IT, ru→RU, ar→SA, hi→IN, id→ID, nl→NL, pl→PL, sv→SE, th→TH, tr→TR, uk→UA, vi→VN; a tag with a region uses its region; unknown → a generic language icon. Name shown next to the flag. **Yes.**

Q6 Flags appear in the per-work picker, the chapter badge and Settings › Language › Reading languages. **Yes.**

## Assumptions
- Needs a new ADR (extends 0075, which left per-work language as follow-up).
- flag-icons license notice goes wherever third-party notices live in the repo.
- Chat may be Portuguese but every artifact (code, strings in values/, docs, commits) is English; add pt and zh translations for new strings.
