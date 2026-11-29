# 0117: Titles language per source

Status: accepted, 2026-11-29. Amends [0041](0041-content-language.md). Issue #400.

## Context
[0041](0041-content-language.md) gave one global language for titles and descriptions. Sources differ: one reads best in the user's language, another should show the original text, and a Japanese source may offer a romanized title. A single global pick cannot serve all of them.

## Decision
- **A per-source override** (`content.source.<extensionId>.titlesLanguage`, synced) next to the global default (`content.titlesLanguage`). Empty means "use the default"; otherwise it holds the same values as the global pick: the app's language, *Original*, or a language tag.
- **The extension page** has a *Titles language* row: *Use default*, *App language*, *Original*, or a language. The languages are the ones the source publishes in plus the common ones.
- **The runtime gets the resolved value** as `contentLanguage` (API 1.23.0): the source's pick when set, otherwise the global one. A runtime is opened for each call, so a change applies to the next call.
- **Romanized tags** (`ja-ro`, `ko-ro`, `zh-ro`) are a choice.
- **Choosing alternative titles is the extension's job** ([0003](0003-extension-trust.md)): the host only passes the tag.

## Alternatives
- **A per-source reading-languages override.** Dropped: the per-work language pick ([0089](0089-per-work-reading-languages.md)) covers it.

## Consequences
- What the library already stores keeps its old text until a refresh, as with the global setting.
- An extension that does not read `contentLanguage` ignores the override.
