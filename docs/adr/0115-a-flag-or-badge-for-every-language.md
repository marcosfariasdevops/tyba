# 0115: A flag or a badge for every language

Status: accepted, 2026-11-29. Amends [0089](0089-per-work-reading-languages.md). Issue #390. Amended by [0124](0124-one-adaptive-dialog-and-one-language-picker.md): the app language list is the language picker.

## Context
- MangaDex tags drew no flag when the language was not among 24 bundled flags (Czech, Hungarian, Latin, ...), and a romanized tag (`ja-ro`) looked like nothing at all.
- Settings > Language's app language list and Settings > Privacy > Network's WireGuard country list showed names only.

## Decision
- The flag of every country (ISO 3166-1 alpha-2, 249) is bundled as a vector drawable, converted from country-flag-icons (MIT, credited in About) by `scripts/dev/flags.sh`, which downloads the npm package at a pinned version and checksum. The package's non-ISO flags (EU, Kosovo, Ascension and the like) are skipped. A flag is never edited by hand; the script is rerun.
- A language tag draws a mark by this rule: `_` becomes `-` and the tag is lowercased; a `-ro` suffix (MangaDex's romanized tags; `ro` alone is Romanian) marks it romanized and resolves it as its base; a table of tags whose region is not a country the reader means (`pt-pt`, `es-419`, `es-la`, the `zh` scripts and regions), then the tag's own two-letter region when its flag is bundled, then the language's usual country; else a letters badge (the primary language code, uppercased, at most three letters).
- A country mark is the flag; a romanized one adds a small "R" on its bottom end corner. A letters badge is a neutral 3:2 box with the letters. Languages with no country of their own, or whose country's flag already stands for another language (Latin, Esperanto, Catalan, Basque, Galician, Chuvash, Javanese, Tamil, Telugu, Tigrinya), get letters on purpose. Languages spoken in several countries (`ar`, `en`, `es`) keep the usual country.
- `ChoiceRow` and its dialog take an optional leading slot per option. The app language picker uses it with `LanguageFlag`, and the WireGuard country choice with `CountryFlag` (the city row has none: a city has no flag of its own).

## Consequences
- The flags add 249 vector files, about 262 KB of XML in the drawable directory; the largest (`flag_io`) is about 6 KB.
- A code MangaDex adds later shows letters until it is added to the language table.
- Every flag of the package is bundled, so any region tag and any VPN provider country has one.
