# 0026: Titles stay in the languages the user reads; the host picks, the source supplies

Status: accepted

## Context
A source such as YouTube translates titles and descriptions into the language it is asked for. One language pick per source (app language, Original or a tag) cannot say what a person who reads two languages wants: keep what is written in either of them, and translate the rest. Which text to show depends on the user's languages, so every source would repeat the same rule.

## Decision
- The user keeps an ordered list of **languages they read** (`content.keptLanguages`, synced; the app language when empty) and one rule for **other languages** (`content.otherLanguages`, synced): keep the original, the app language, or a language tag. A source may override only the rule for other languages.
- A source sends what it has: the text in the target language, the original text and the original's language (extension API 2.1.0 for items, 2.2.0 for a series header). It receives the target as `contentLanguage` and the list as `keptLanguages`.
- The host picks: the original when its language is one the user reads (compared by primary language subtag, so `pt` and `pt-BR` match), else the text the source sent. When the source does not name the original's language, the target text shows.
- A detail page and a series page can switch a title between the user's languages, the original and the target, and load any other language the source offers on demand (`localizedText`, `localizedSeriesText`). Fetched variants are cached; the pick lasts for the session.
- **A model may supply a translated title or description** where the text is in none of the user's languages. This is off by default, on each device. Each goes only to the provider picked for it: the device, the user's own server on their network, or an outside service after consent to its host. When it fails no other provider is asked, and what the content gate masks is never sent.
- The specification is in [docs/library.md](../library.md#languages-and-titles) and [docs/extensions.md](../extensions.md).

## Alternatives
- One pick per source, as before: cannot express "keep these, translate the rest".
- The source decides from `keptLanguages` alone: every extension would carry the same rule.
- On-device language detection when a source does not say: wrong on short titles; it can come later.

## Consequences
- A source that sends no original or no language keeps today's behaviour: the text it sends in the target language.
- Showing originals may cost a source extra requests (YouTube's oEmbed per item).
- While the new rule has no stored value, it reads as the old `content.titlesLanguage`, so no device overwrites a synced choice.
